# Development Workflow

Standard GitHub flow, adapted so the repository history tells the scalability story.

## Branches

- `main` is always buildable and tested. Nobody commits to it directly after the bootstrap commit; everything lands through PRs.
- Branch names:
  - `feature/<stage>-<short-name>` for features, e.g. `feature/s1-booking-flow`
  - `perf/<issue#>-<short-name>` for an investigation or fix of a measured problem
  - `docs/...` and `chore/...` for docs and tooling

## Issues

| Type | When it's opened | What it contains |
|---|---|---|
| **Stage** (label `stage`) | One per stage | Requirement, scope, acceptance criteria (from the stage plan) |
| **Feature** (label `feature`) | A unit of stage work | What, why, done-criteria |
| **Performance problem** (label `perf`) | **Only after a problem is observed in a measurement**, never in advance | Observation, metric, evidence, hypothesis, reproduction steps. The root cause is added after investigation. Tags: FACT / ASSUMPTION / HYPOTHESIS / MEASURED RESULT |

GitHub issues are optional. Every problem is recorded in `docs/stages/` either way.

## Pull requests

- One PR per feature, or one PR per fix. **A fix PR contains one controlled change.**
- The PR description links its issue (`Closes #N`).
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

1. Open a Stage issue.
2. Feature branches → PRs → merge.
3. Run the baseline load test and record it in `docs/stages/NN-*.md`.
4. If the measurements show degradation: open a perf issue → investigate → fix PR with before/after → re-measure.
5. Close the Stage issue when its acceptance criteria are met.
