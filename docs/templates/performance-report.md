# Stage N — Performance & Evaluation Report

<!--
Reusable template for every stage. Keep the section numbers stable so reports can be compared
side by side. Tag every claim: FACT (with source) / ASSUMPTION / HYPOTHESIS / MEASURED RESULT /
ROOT CAUSE / NOT VERIFIED.
-->

| | |
|---|---|
| **Report ID** | PER-SN-<seq> |
| **Stage / release** | Stage N: <name> · commit `<sha>` |
| **Date** | YYYY-MM-DD |
| **Author** | |
| **Status** | Draft / Final |
| **Verdict** | PASS / PASS WITH OBSERVATIONS / FAIL |

## 1. Executive summary
Three to five sentences: what was tested, under what load, the verdict, the headline numbers, and the single most important observation or risk.

## 2. Objectives and scope
- **Questions this test answers**
- **In scope:** endpoints and flows
- **Out of scope:** and why

## 3. System under test
Architecture diagram, component versions, and the configuration that matters for performance (pools, threads, JVM flags). Changes since the previous stage.

## 4. Test environment
Hardware, how resources are partitioned between containers, isolation measures, and known environmental limits.

## 5. Workload model
Users, think time, request mix, payloads, dataset (size, how it's generated), run shape (warm-up / steady / stop), number of repetitions. The predicted throughput, and the model it comes from.

## 6. Results
### 6.1 Run validity
### 6.2 Throughput
### 6.3 Latency: client side, overall and per endpoint, with sample counts
### 6.4 Latency: server side
### 6.5 Errors
### 6.6 Resource utilisation: application (CPU, heap, GC, threads, connection pool)
### 6.7 Resource utilisation: database (statements, cache, connections, locks)
### 6.8 Run-to-run variation

## 7. Correctness verification
Invariants, concurrency tests, data-integrity checks.

## 8. Analysis and observations
Numbered observations, each with its evidence and an evidence tag. Separate what was measured from what is hypothesised.

## 9. Comparison with previous stage
For Stage 1, "n/a (first baseline)". From Stage 2 on: a before/after table under an identical workload, where applicable.

## 10. Issues found
A link to a GitHub issue for each **real, observed** problem. "None" is a valid answer.

## 11. Risks, limitations and threats to validity

## 12. Recommendations and next steps

## Appendix
- A. Raw results: paths to each run directory
- B. How to reproduce: exact commands
- C. Metric definitions: how each number is computed
