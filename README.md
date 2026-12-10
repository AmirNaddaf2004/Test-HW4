# Course Enrollment Testing Lab

## 1. Project Overview

This project is a testing laboratory for the Course Enrollment application. The goal is to evaluate the application through different software testing techniques, including specification-based testing, structural testing, and mutation testing.

The assignment is organized into four stages:

- **AI-Generated Baseline:** Establish an initial set of tests and analysis generated with the assistance of an AI/LLM.
- **Black-Box Testing:** Design tests using Equivalence Partitioning (EP), Boundary Value Analysis (BVA), and Finite State Machine (FSM) modeling.
- **White-Box Testing:** Analyze the program structure using Control Flow Graphs (CFGs), Edge-Pair Coverage, and Condition/Decision Coverage (CACC).
- **Mutation Testing:** Evaluate the effectiveness of the test suite by identifying and killing program mutants.

The production code is provided as the subject of the assignment. Your task is to develop the test suites and document your analysis without modifying the original implementation.

## 2. Project Structure

The test source directory is organized into the following packages:

```text
src/test/java/edu/university/enrollment/
├── baseline_ai/   # Initial AI-generated tests
├── blackbox/      # EP, BVA, FSM, and transition-pair tests
├── whitebox/      # Edge-Pair and CACC tests
└── mutation/      # Tests targeting surviving mutants
```

Keep each test suite in its corresponding package. Tests generated during the initial AI-assisted stage must remain separate from the tests you develop in later stages.


## 3. Environment and Configuration

The project uses the following tools and technologies:

- JDK 17 or newer
- Apache Maven 3.9 or newer (recommended)
- JUnit 5 for unit testing
- JaCoCo for code coverage measurement
- PITest for mutation testing


## 4. Running the Tests

Run the following commands from the project root directory.

### 4.1. Execute JUnit Tests

```powershell
mvn clean test
```

This command compiles the project and executes the available JUnit tests.

### 4.2. Generate the JaCoCo Report

```powershell
mvn clean test jacoco:report
```

After the command completes, open the generated HTML report:

```text
target/site/jacoco/index.html
```

### 4.3. Run Mutation Testing

```powershell
mvn test org.pitest:pitest-maven:mutationCoverage
```

The PITest HTML report is generated at:

```text
target/pit-reports/index.html
```

## 5. Reviewed Results

The production classes match the official starter repository. The original AI
baseline tests and historical reports under `reports/baseline/` are unchanged.

| Suite | JUnit executions | JaCoCo lines | JaCoCo branches | PIT mutations killed |
| --- | ---: | ---: | ---: | ---: |
| Original baseline | 12 | 130/133 | 90/102 | 131/172 |
| Baseline + blackbox + whitebox | 117 | 131/133 | 96/102 | 154/172 |
| All packages | 129 | 132/133 | 100/102 | 169/172 |

The middle row is the run after assignment parts 1 and 2, before adding the
targeted tests in `mutation/`. It includes the unchanged baseline together
with `blackbox/` and `whitebox/`, as requested in section 3-1 of the assignment.

The three remaining mutants are equivalent under the public API invariants
explained in the report. The final mutation score and test strength are both
98.26%. All JUnit executions pass. Parameterized invocations count separately.

- Final coverage: [JaCoCo](reports/final/jacoco/index.html)
- Final mutations: [PITest](reports/final/pitest/index.html)
- Final results by class: [PITest class summary](reports/final/pitest/edu.university.enrollment/index.html)
- Intermediate measurements: `reports/structural/`
- Independent baseline rerun: `reports/recheck/baseline/`
- Machine-readable counts: each stage's `summary.json`

Use a clean build for comparisons. Stale incremental class files can change
PIT's bytecode-level mutation set even when the Java source is unchanged.

## 6. Report and Handwritten Diagrams

The assignment report is [report.pdf](report.pdf) at the repository root.
It is typeset in LaTeX with the same Amiri font used for the previous report.
Only the report PDF is versioned; its LaTeX source, fonts and build files are
kept in the local workspace.

The report includes the reviewed handwritten photographs: the FSM transition
legend on page 3, its diagram and notes on page 4, and the CFG on page 5.
The CFG uses numbered circular nodes and double circles for returns. The FSM
shows the payment failure counter as three substates inside PENDING_PAYMENT,
matching the state refinement used in the lectures. Its two internal failure
arrows are the two cases of transition T5. The handwriting is preserved; the
typed captions clarify the lock boundary and capacity notation.

The original raw EP/BVA table and FSM response from the baseline AI session
were not retained. The report states this limitation and criticizes only the
available tests, without reconstructing an alleged original response.

## 7. Reproduce the Review

The scripts use Python 3's standard library. Maven and JDK must be on PATH.

```powershell
python scripts/measure.py all
python scripts/check_analysis.py
python scripts/check_challenges.py
```

`measure.py` runs isolated clean builds for the three suites. It preserves
the historical baseline, replaces generated final reports only after a
successful run and saves a fresh baseline rerun separately. `check_analysis.py`
checks starter-code hashes, baseline immutability, all 16 edge pairs, the
nine-path minimum, CACC pairs and the selected mutation identities.
`check_challenges.py` runs the two conceptual counterexamples in temporary
copies; it never edits the production sources. Build and diagnostic files stay
under ignored `tmp/`, `target/` and `report/`.

If tests or PIT settings change, rerun measurements and update the report's
counts and actual PIT summary screenshot before building the PDF. The reported
129-test division-order counterexample deliberately documents the current
suite's limitation; it is not a claim that the suite detects every fault.

## 8. Submission

The completed report and handwritten diagrams are included in `report.pdf`.
Submit the repository URL and the full
hash of the final commit to eLearn. One team member submits for the group.
Keep the repository private through 1405/09/24 and make it public afterward,
as required by the assignment. The submitted commit must precede the deadline.
No separate code ZIP is requested in the assignment.
