---
type: Project Note
title: What this means for Chesswatcher
description: How the paper applies to the occupancy proof of concept.
status: draft
generated: { by: claude-code/claude-sonnet-5-6, at: "2026-12-27T22:17:47Z" }
---

# What this means for Chesswatcher

The first step is a [proof of concept](../../docs/requirements.md): photograph a board and
report which squares are occupied, with the pretrained model on the phone.

| The proof of concept needs | The paper gives |
| --- | --- |
| Occupied squares from one photo | [Occupancy classification](../paper/occupancy-classification.md) |
| Board corners | [Automatic finder](../paper/board-localisation.md), or tapping |
| Running on Android | Python; see [reuse](../code/reuse-on-android.md) |

For where to put the phone, see the [README](../../README.md#where-to-put-the-camera).

Later features, such as naming pieces ([needs fine-tuning](../paper/transfer-learning.md)) or
following a game, are not decided.
