#!/usr/bin/env bash
# Kept for the Stage 1 procedure: now a thin wrapper over the generalised runner.
#   loadtest/run-stage1.sh [--smoke]  ==  loadtest/run.sh --scenario stage1 --dataset A --label stage1-A [--smoke]
# (Stage 1's own baseline runs, in results/stage-1/, were made with the version of this script at the
# Stage 1 tag; the procedure is unchanged.) Results go to results/stage-2/<label>/ unless RESULTS_ROOT is set.
exec "$(dirname "$0")/run.sh" --scenario stage1 --dataset A --label "${LABEL:-stage1-A}" "$@"
