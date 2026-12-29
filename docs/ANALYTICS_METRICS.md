# Risk analytics and metric definitions

## Source of truth

Operational metrics must be derived from persisted backend records or explicitly labelled snapshots. The operations console must not generate sample values or infer missing counts. A missing metric is displayed as unavailable (`—`), not as zero.

The dashboard summary endpoint is the aggregate source for transaction and decision totals. The investigation list used on the overview currently loads a bounded page (up to 100 cases); any resolution counts calculated from this in-memory page must be labelled **loaded-page counts**, not system-wide totals.

## Operational metrics

| Metric | Definition | Source |
|---|---|---|
| Total transactions | Number of persisted transactions in the dashboard's defined scope | Dashboard summary API |
| Evaluated transactions | Number of transactions with a completed risk evaluation | Dashboard summary API |
| PASS decisions | Persisted live decisions with outcome `PASS` | Dashboard summary API |
| REVIEW decisions | Persisted live decisions with outcome `REVIEW` | Dashboard summary API |
| BLOCK decisions | Persisted live decisions with outcome `BLOCK` | Dashboard summary API |
| Open investigations | Cases currently in `OPEN` or `IN_PROGRESS` | Investigation API / dashboard summary |
| Confirmed fraud | Resolved cases labelled `CONFIRMED_FRAUD` | Investigation resolution records |
| Confirmed legitimate | Resolved cases labelled `CONFIRMED_LEGITIMATE` | Investigation resolution records |
| Inconclusive | Resolved cases labelled `INCONCLUSIVE` | Investigation resolution records |
| Replay distribution | Replay-only counts split by PASS/REVIEW/BLOCK for a given run | Replay run/results |

For a metric to be system-wide, it must be computed by the backend over the full dataset or returned by the summary API. A page of recent cases is not a substitute for the complete case table.

## False-positive terminology

A true false-positive rate (FPR) is:

`FP / (FP + TN)`

This requires ground-truth labels for both legitimate transactions that were flagged (false positives) and legitimate transactions that were passed (true negatives). The current investigation workflow primarily labels cases raised for REVIEW/BLOCK; it does not automatically label every PASS transaction. Therefore, the project must **not** claim a statistically valid overall FPR from investigation cases alone.

For flagged cases with conclusive adjudications, a different metric can be reported:

`Confirmed-legitimate share among conclusive adjudicated alerts = confirmed legitimate / (confirmed legitimate + confirmed fraud)`

This is an alert-level false-discovery share, not the classical false-positive rate. Inconclusive cases are excluded from that denominator and must be reported separately. Every dashboard or report must name the metric accurately and display its denominator and time scope.

## Precision and recall

- Precision requires confirmed fraud and confirmed legitimate outcomes among flagged transactions, with adjudication coverage reported.
- Recall requires the total number of actual fraud cases, including fraud that was not flagged. The current workflow cannot calculate reliable recall unless confirmed fraud labels are available for transactions outside the investigation queue.
- F1 score must not be displayed unless both precision and recall are computed from a complete, consistently labelled population.

## Investigation service-level metrics

Average or median time to resolution can be computed from case creation and resolution timestamps for resolved cases. Report the sample size, date range, and whether reopened cases are included. Do not silently treat unresolved cases as zero-duration records.

## Replay metrics

For each replay run, retain:

- rule-set version ID and version number;
- occurrence-time range;
- total scanned transactions;
- replay PASS, REVIEW, and BLOCK counts;
- counts where the replay outcome differs from the stored original outcome;
- counts where the replay score differs from the stored original score;
- completion status and timestamps.

A changed outcome is a policy comparison, not proof that the new policy is more accurate. Accuracy requires independent ground truth.
