"""Compile the Persian report and drawing guide with XeLaTeX."""
from pathlib import Path
import re
import shutil
import subprocess

ROOT = Path(__file__).resolve().parents[1]


def build(name, destination):
    engine = shutil.which("xelatex")
    if not engine:
        raise SystemExit("Install XeLaTeX with XePersian, then rerun this script.")
    folder = ROOT / "report/build"
    folder.mkdir(parents=True, exist_ok=True)
    args = [engine, "-interaction=nonstopmode", "-halt-on-error", "-no-shell-escape",
            f"-output-directory={folder}"]
    version = subprocess.check_output([engine, "--version"], text=True, errors="replace")
    if "MiKTeX" in version:
        args.append("--disable-installer")
    for pass_number in (1, 2):
        result = subprocess.run(args + [name + ".tex"], cwd=ROOT / "report", capture_output=True)
        (folder / f"{name}-{pass_number}.txt").write_bytes(result.stdout + result.stderr)
        if result.returncode:
            raise SystemExit(f"Compile failed: report/build/{name}-{pass_number}.txt")
    log = (folder / (name + ".log")).read_text(encoding="utf-8", errors="replace")
    if re.search(r"Missing character:|Overfull \\[hv]box|There were undefined references", log):
        raise SystemExit(f"Layout/reference warning: report/build/{name}.log")
    shutil.copyfile(folder / (name + ".pdf"), ROOT / destination)
    print(destination, flush=True)


if __name__ == "__main__":
    build("main", "report.pdf")
    build("drawing-guide", "report/drawing-guide.pdf")
