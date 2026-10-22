# Development Workflow

Standard GitHub flow, adapted so the repository history tells the scalability story.

## Branches

- `main` is always buildable and tested. Nobody commits to it directly after the bootstrap commit; everything lands through PRs.
- Branch names:
  - `feature/<stage>-<short-name>` for features, e.g. `feature/s1-booking-flow`
  - `perf/<issue#>-<short-name>` for an investigation or fix of a measured problem
  - `docs/...` and `chore/...` for docs and tooling

## Issues: only for real, observed problems

- **An issue is opened only when a problem is actually observed**: a measured degradation, a failing invariant, or a bug found in testing or load runs.
- It contains observation, metrics, evidence, hypothesis and reproduction steps. The root cause is added after investigation. Tags: FACT / ASSUMPTION / HYPOTHESIS / MEASURED RESULT. Label: `perf` or `bug`.
- **Stage features, scope and acceptance criteria are not issues.** They live in the stage plan (`docs/0N-stage-N-plan.md`) and are delivered through feature PRs.
- **A stage with no observed problem has no issues.** Issues are never created in advance to match the six target problem classes.

## Pull requests

- One PR per feature, or one PR per fix. **A fix PR contains one controlled change.**
- A fix PR links its problem issue (`Closes #N`). A feature PR links the stage plan section it implements and the acceptance criteria it satisfies.
- A feature PR lists the tests it adds.
- A **perf PR** must include before/after measurements taken under the identical workload, dataset and environment, plus the regression test or scenario that reproduces the problem.
- Merge with **merge commits**, not squashes, so the individual development steps stay visible in history.
- Before merging:
  - `./mvnw -B verify` passes;
  - docs are updated where behaviour changed;
  - nothing outside the current stage's scope is included.

## Commits

- Small and meaningful; each one leaves the build green.
- Messages describe what actually happened.
- No manufactured problem or fix commits.

## Stage lifecycle

1. Stage plan doc defines scope and acceptance criteria.
2. Feature branches → PRs → merge.
3. Run the load test and record it in `docs/stages/NN-*.md`.
4. **Only if** a measurement or test shows a real problem: open an issue → investigate → fix PR with before/after → re-measure.
5. The stage is complete when its acceptance criteria are met (tracked in the stage record).
