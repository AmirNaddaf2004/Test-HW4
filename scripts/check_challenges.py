"""Run the report's counterexamples in temporary copies, never in src/main."""
from pathlib import Path
import json
import shutil
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[1]
PACKAGE = Path("src/main/java/edu/university/enrollment")


def run(command, cwd):
    result = subprocess.run(command, cwd=cwd, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
    if result.returncode:
        raise RuntimeError(result.stdout.decode("utf-8", errors="replace"))
    return result.stdout.decode("utf-8", errors="replace")


def main():
    destination = ROOT / "tmp/challenges"
    destination.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=destination) as tmp:
        copy = Path(tmp)
        shutil.copyfile(ROOT / "pom.xml", copy / "pom.xml")
        shutil.copytree(ROOT / "src", copy / "src")
        original = (copy / PACKAGE / "CourseEnrollment.java").read_text(encoding="utf-8")
        java = shutil.which("java")
        javac = shutil.which("javac")
        probe = copy / "Probe.java"
        probe.write_text('''import edu.university.enrollment.*;
public class Probe {
 public static void main(String[] args) {
  Participant p = new Participant("P",25,1,false,true);
  System.out.println(new CourseEnrollment(1,0,false).calculatePayableAmount(p));
  System.out.println(new CourseEnrollment(1,1000,false).calculatePayableAmount(p));
  System.out.println(new CourseEnrollment(1,199,false).calculatePayableAmount(
      new Participant("N",25,0,false,false)));
 }
}
''', encoding="utf-8")
        source = copy / PACKAGE / "CourseEnrollment.java"
        outputs = {}
        variants = {
            "original": original,
            "weak": original.replace("discount + 10", "discount - 10"),
            "division_order": original.replace("return basePrice - (basePrice * discount / 100);",
                "long discountAmount = (basePrice / 100) * discount;\n        return basePrice - discountAmount;")}
        for variant, content in variants.items():
            source.write_text(content, encoding="utf-8")
            classes = copy / variant
            classes.mkdir()
            run([javac, "--release", "17", "-d", str(classes),
                 *map(str, (copy / PACKAGE).glob("*.java")), str(probe)], copy)
            outputs[variant] = run([java, "-cp", str(classes), "Probe"], copy).splitlines()
        assert outputs["original"] == ["0", "750", "190"]
        assert outputs["weak"] == ["0", "950", "190"]
        assert outputs["division_order"] == ["0", "750", "194"]
        result = run([shutil.which("mvn"), "-o", "-B", "-ntp", "clean", "test"], copy)
        expected = json.loads((ROOT / "reports/final/summary.json").read_text(encoding="utf-8"))["junit_executions"]
        assert f"Tests run: {expected}, Failures: 0, Errors: 0" in result
        (destination / "division-order.log").write_text(result, encoding="utf-8")
        print("PASS: weak/strong outputs", outputs)
        print(f"PASS: all {expected} final tests accept the hypothetical division-order fault")
        print("Production sources were not edited.")


if __name__ == "__main__":
    main()
