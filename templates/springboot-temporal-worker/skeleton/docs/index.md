# ${{ values.name }}

${{ values.description }}

A Temporal worker on the Adhar platform. It runs the `OrderFulfilment` workflow
on task queue `${{ values.name }}`, in the Temporal namespace of whichever
environment it is deployed to (`dev`, `test`, `prod`).

| | |
|---|---|
| Workflow type | `OrderFulfilment` - reserve, approve (at or above ${{ values.approvalThreshold }}), charge, cool off (${{ values.coolingOff }}), ship |
| Update | `approveOrder` `{actor, decision: approve\|reject, comment}` - refused for the order's own submitter |
| Signal | `cancelOrder` `{reason}` - honoured until the order ships |
| Query | `status` |
| Approval timeout | ${{ values.approvalTimeout }}, then the order is rejected and compensated |

- [Architecture](architecture.md): how the worker, Temporal and the platform fit together.
- [Operations](operations.md): enabling Temporal, starting and acting on runs, alerts, troubleshooting.
