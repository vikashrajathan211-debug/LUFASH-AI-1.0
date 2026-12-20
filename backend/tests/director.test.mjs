import test from "node:test";
import assert from "node:assert/strict";
import { buildDirectorPlan } from "../src/managers/DirectorPlanner.mjs";

test("DirectorPlanner builds chronological actions, exact frames, and separate character IDs", () => {
  const plan = buildDirectorPlan({
    prompt: "A man walks towards the door, stops, looks back and speaks.",
    durationSeconds: 10,
    aspectRatio: "16:9",
    resolution: "1080p",
    referenceImages: [{ role: "character" }, { role: "character" }],
  });

  assert.equal(plan.version, "1.0.2");
  assert.equal(plan.totalTargetFrames, 240);
  assert.equal(plan.exactDurationAchievable, true);
  assert.equal(plan.characters.length, 2);
  assert.equal(plan.characters[0].characterId, "CHARACTER 01");
  assert.equal(plan.characters[1].characterId, "CHARACTER 02");
  assert.equal(plan.characters[0].traitsConfirmedByVisionModel, false);
  assert.equal(plan.timelineSegments[0].startFrame, 0);
  assert.equal(plan.timelineSegments.at(-1).endFrame, 240);
  assert.ok(plan.actions.some((a) => a.motionType === "walking"));
  assert.ok(plan.actions.some((a) => a.isSpeaking));
});

test("DirectorPlanner flags unsupported duration honestly", () => {
  const plan = buildDirectorPlan({
    prompt: "A woman runs down the street.",
    durationSeconds: 15,
    supportedDurations: [5, 6, 8, 10],
  });

  assert.equal(plan.exactDurationAchievable, false);
  assert.equal(plan.totalTargetFrames, 360);
});
