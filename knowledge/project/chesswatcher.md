---
type: Project Note
title: What this means for Chesswatcher
description: How the paper compares with what we want, and the open decisions.
status: draft
generated: { by: claude-code/claude-sonnet-5-6, at: "2026-12-27T22:04:48Z" }
---

# What this means for Chesswatcher

Development process and feature set are **to be decided**. Nothing here is a plan.

| We want | The paper gives |
| --- | --- |
| Learn my set before the game | [Two starting-position photos](../paper/transfer-learning.md) |
| Phone fixed where it fits best | Trained for 45 to 60 degrees, at a player's side |
| Follow a live game | Single photos only; following would be ours to add |
| Runs on an Android phone | Python; see [reuse](../code/reuse-on-android.md) |

Open decisions:

1. Where does fine-tuning run: a computer, a cloud service or the phone?
2. Must the phone be at a player's side? At the side of the board the crops no longer fit.
3. Do we use the chess rules to correct readings? The paper does not.

