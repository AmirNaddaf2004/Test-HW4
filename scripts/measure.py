"""Reproduce comparable baseline, structural and final reports without changing tests."""
import argparse
from collections import Counter
import json
from pathlib import Path
import shutil
import subprocess
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
STAGES = {
    "baseline": ("edu.university.enrollment.baseline_ai.*Test", "reports/recheck/baseline"),
    "structural": ("edu.university.enrollment.baseline_ai.*Test,edu.university.enrollment.blackbox.*Test,"
                   "edu.university.enrollment.whitebox.*Test", "reports/structural"),
    "final": ("edu.university.enrollment.*.*Test", "reports/final"),
}


def summarize(folder):
    jacoco = ET.parse(folder / "jacoco/jacoco.xml").getroot()
    counters = {n.get("type"): {k: int(n.get(k)) for k in ("missed", "covered")}
                for n in jacoco.findall("counter")}
    mutations = ET.parse(folder / "pitest/mutations.xml").getroot()
    statuses = Counter(m.get("status") for m in mutations)
    tests = [ET.parse(p).getroot() for p in (folder / "junit").glob("TEST-*.xml")]
    return {"junit_executions": sum(int(t.get("tests")) for t in tests),
            "failures": sum(int(t.get("failures")) + int(t.get("errors")) for t in tests),
            "jacoco": counters, "pitest": dict(statuses),
            "mutation_score": statuses["KILLED"] / len(mutations),
            "test_strength": statuses["KILLED"] / (len(mutations) - statuses["NO_COVERAGE"])}


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("stage", choices=[*STAGES, "all"], default="all", nargs="?")
    args = parser.parse_args()
    maven = shutil.which("mvn")
    if not maven:
        raise SystemExit("Maven is not on PATH")
    for stage in STAGES if args.stage == "all" else [args.stage]:
        tests, destination = STAGES[stage]
        folder = ROOT / destination
        logdir = ROOT / "tmp/measure"
        logdir.mkdir(parents=True, exist_ok=True)
        command = [maven, "-B", "-ntp", "clean", "test", "jacoco:report",
                   "org.pitest:pitest-maven:mutationCoverage",
                   f"-Dtest={tests}", f"-DtargetTests={tests}"]
        print("Running", stage, flush=True)
        result = subprocess.run(command, cwd=ROOT, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
        (logdir / f"{stage}.log").write_bytes(result.stdout)
        if result.returncode:
            raise SystemExit(f"{stage} failed: see tmp/measure/{stage}.log")
        # Replace only known generated report folders after a successful run.
        folder.mkdir(parents=True, exist_ok=True)
        for source, name in [(ROOT / "target/site/jacoco", "jacoco"),
                             (ROOT / "target/pit-reports", "pitest"),
                             (ROOT / "target/surefire-reports", "junit")]:
            target = folder / name
            if target.resolve().parent != folder.resolve():
                raise SystemExit("Report destination escaped stage folder")
            if target.exists():
                shutil.rmtree(target)
            shutil.copytree(source, target, ignore=shutil.ignore_patterns("*.dump", "*.dumpstream"))
        data = summarize(folder)
        (folder / "summary.json").write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")
        print(stage, json.dumps(data), flush=True)


if __name__ == "__main__":
    main()
