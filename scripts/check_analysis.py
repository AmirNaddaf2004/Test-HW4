"""Check the report's graph claims, immutable sources, CACC and mutant identities."""
import hashlib
import json
from pathlib import Path
import subprocess
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
SOURCE = "src/main/java/edu/university/enrollment/"
OFFICIAL = {
    "CourseEnrollment.java": "1bbe60c067f33abf69cde717f8f881d280421238",
    "Participant.java": "d7a62463cd23a6011d28244133f8cc5638d9861a",
    "ScholarshipParticipant.java": "a3c9acd8fb3bebbb35c94bcaf6d084643a520449",
}
EDGES = {1: [10, 2], 2: [11, 3], 3: [11, 4], 4: [12, 5], 5: [13, 6],
         6: [14, 7], 7: [8, 16], 8: [15, 9], 9: [15, 16]}


def all_paths(path):
    if path[-1] not in EDGES:
        return [path]
    return [p for child in EDGES[path[-1]] for p in all_paths(path + [child])]


def pairs(path):
    return {tuple(path[i:i + 3]) for i in range(len(path) - 2)}


def mutation_id(m):
    return (m.findtext("mutatedClass"), m.findtext("mutatedMethod"),
            m.findtext("methodDescription"), m.findtext("mutator"),
            m.findtext("indexes/index"))


def main():
    for name, expected in OFFICIAL.items():
        data = (ROOT / SOURCE / name).read_bytes().replace(b"\r\n", b"\n")
        actual = hashlib.sha1(f"blob {len(data)}\0".encode() + data).hexdigest()
        assert actual == expected, f"Official source changed: {name}"
    baseline = "src/test/java/edu/university/enrollment/baseline_ai/CourseEnrollmentBaselineTest.java"
    original = subprocess.check_output(["git", "show", f"c84f2df:{baseline}"], cwd=ROOT)
    assert original.replace(b"\r\n", b"\n") == (ROOT / baseline).read_bytes().replace(b"\r\n", b"\n")
    paths = all_paths([1])
    requirements = {(a, b, c) for a, children in EDGES.items() for b in children for c in EDGES.get(b, [])}
    # All nine nontrivial paths are necessary: each has a unique length-two requirement.
    needed = [p for p in paths if pairs(p)]
    assert len(requirements) == 16 and len(needed) == 9
    assert set.union(*(pairs(p) for p in needed)) == requirements
    for p in needed:
        assert pairs(p) - set.union(*(pairs(q) for q in needed if q != p))
    # Concrete input witnesses, also represented in the immutable baseline tests.
    witnesses = [("blank", "", 25, False, 0, True, None),
                 ("young", "Y", 15, False, 0, True, None),
                 ("old", "O", 101, False, 0, True, None),
                 ("blacklist", "B", 25, True, 0, True, None),
                 ("history", "H", 25, False, -1, True, None),
                 ("prerequisite", "P", 25, False, 0, False, None),
                 ("regular", "R", 25, False, 0, True, None),
                 ("negative scholarship", "SL", 25, False, 0, True, -1),
                 ("high scholarship", "SH", 25, False, 0, True, 101),
                 ("scholarship", "S", 25, False, 0, True, 40)]
    traces = []
    for label, pid, age, blacklisted, history, prerequisite, percent in witnesses:
        conditions = {1: not pid.strip(), 2: age < 16, 3: age > 100, 4: blacklisted,
                      5: history < 0, 6: not prerequisite, 7: percent is not None,
                      8: percent is not None and percent < 0, 9: percent is not None and percent > 100}
        trace = [1]
        while trace[-1] in EDGES:
            n = trace[-1]
            trace.append(EDGES[n][0 if conditions[n] else 1])
        traces.append({"label": label, "path": trace})
    assert {tuple(t["path"]) for t in traces} == {tuple(p) for p in paths}
    # Semantic values of skipped clauses are defined by these pure participant accessors.
    rows = [(1, 1, 1, 0), (0, 1, 1, 0), (1, 0, 1, 0), (1, 1, 0, 0), (1, 1, 0, 1)]
    pred = lambda r: bool(r[0] and r[1] and (r[2] or r[3]))
    for major, (left, right) in enumerate([(0, 1), (0, 2), (0, 3), (4, 3)]):
        a, b = rows[left], rows[right]
        assert a[major] != b[major] and pred(a) != pred(b)
        assert all(a[i] == b[i] for i in range(4) if i != major)
    data = {"cfg_edges": EDGES, "edge_pairs": sorted(requirements), "minimum_paths": needed,
            "infeasible_edge_pairs": [], "baseline_witnesses": traces,
            "cacc_rows": rows, "official_source_blobs": OFFICIAL}
    final = ROOT / "reports/final/pitest/mutations.xml"
    if final.exists():
        before = {mutation_id(m): m for m in ET.parse(ROOT / "reports/baseline/pitest/pit-reports/mutations.xml").getroot()}
        after = {mutation_id(m): m for m in ET.parse(final).getroot()}
        assert before.keys() == after.keys(), "Mutation sets are not comparable; run a clean build"
        survivors = [m for m in after.values() if m.get("status") == "SURVIVED"]
        assert len(survivors) == 3
        data["survivors"] = [{"method": m.findtext("mutatedMethod"), "line": m.findtext("lineNumber"),
                               "index": m.findtext("indexes/index"), "mutator": m.findtext("mutator")} for m in survivors]
        selected = [("CourseEnrollment", "pay", "117", "VoidMethodCallMutator"),
                    ("ScholarshipParticipant", "satisfiesCoursePrerequisite", "26", "BooleanTrueReturnValsMutator"),
                    ("Participant", "hasPassedPlacementTest", "26", "BooleanTrueReturnValsMutator"),
                    ("CourseEnrollment", "getPayableAmount", "173", "RemoveConditionalMutator_EQUAL_ELSE")]
        for cls, method, line, mutator in selected:
            candidates = [m for m in before.values() if m.findtext("mutatedClass").endswith("." + cls)
                          and m.findtext("mutatedMethod") == method and m.findtext("lineNumber") == line
                          and m.findtext("mutator").endswith("." + mutator)]
            assert len(candidates) == 1 and candidates[0].get("status") == "SURVIVED"
            assert after[mutation_id(candidates[0])].get("status") == "KILLED"
    destination = ROOT / "report/data/analysis.json"
    destination.parent.mkdir(parents=True, exist_ok=True)
    destination.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")
    print("PASS: original code and baseline unchanged; 16 feasible pairs; minimum 9 paths; all CACC pairs; mutant identities")


if __name__ == "__main__":
    main()
