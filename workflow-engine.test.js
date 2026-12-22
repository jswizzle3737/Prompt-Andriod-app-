import test from "node:test";
import assert from "node:assert/strict";
import {
  DEFAULT_WORKFLOWS,
  MAX_WORKFLOW_STEPS,
  QUICK_ACTIONS,
  applyQuickActionOffline,
  computeWordDiff,
  mergeBundles,
  previewBundleMerge,
  quickActionLabel,
  runWorkflowOffline,
  sanitizeWorkflowSteps,
  scorePrompt
} from "./public/workflow-engine.js";

test("sanitizeWorkflowSteps normalizes case, filters invalid IDs, and caps at MAX_WORKFLOW_STEPS", () => {
  const input = [" IMPROVE ", "unknown_step", "Grammar", "shorten", "expand", "professional", "technical", "legal"];
  const cleaned = sanitizeWorkflowSteps(input);
  assert.equal(cleaned.length, MAX_WORKFLOW_STEPS);
  assert.deepEqual(cleaned, ["improve", "grammar", "shorten", "expand", "professional", "technical"]);
  assert.equal(quickActionLabel("grammar"), "Fix grammar");
  assert.equal(QUICK_ACTIONS.length, 8);
  assert.equal(DEFAULT_WORKFLOWS.length, 3);
});

test("runWorkflowOffline chains multi-step passes sequentially and raises prompt quality score", () => {
  const raw = "i dont know please just write stuff about migrating sqlite to room";
  const customWorkflow = {
    id: "wf-custom",
    name: "Tech Spec Polish",
    steps: ["grammar", "improve", "technical", "expand"]
  };

  const beforeScore = scorePrompt(raw).score;
  const result = runWorkflowOffline(raw, customWorkflow);

  assert.deepEqual(result.stepsApplied, ["grammar", "improve", "technical", "expand"]);
  assert.equal(result.stepTrace.length, 4);
  assert.equal((result.output.match(/^Role:/gm) || []).length, 1);
  assert.equal((result.output.match(/^Task:/gm) || []).length, 1);
  assert.match(result.output, /Role: Act as a staff software engineer\./);
  assert.match(result.output, /Technical Requirements:/);
  assert.match(result.output, /Output Format:/);
  assert.ok(scorePrompt(result.output).score > beforeScore);
});

test("applyQuickActionOffline handles legal and friendly passes deterministically", () => {
  const legal = applyQuickActionOffline("Review this vendor SLA clause for termination rights", "legal");
  assert.match(legal, /General Counsel/);
  assert.match(legal, /Legal Review Checks:/);

  const friendly = applyQuickActionOffline("explain how backups work", "friendly");
  assert.match(friendly, /Tone & Style:/);
});

test("computeWordDiff calculates insertions, deletions, and unchanged counts", () => {
  const { segments, stats } = computeWordDiff("write good code", "write clean Kotlin code");
  assert.ok(segments.some((s) => s.op === "delete" && s.text.includes("good")));
  assert.ok(segments.some((s) => s.op === "insert" && s.text.includes("Kotlin")));
  assert.equal(stats.unchangedWords, 2);
  assert.equal(stats.removedWords, 1);
  assert.equal(stats.addedWords, 2);
});

test("previewBundleMerge and mergeBundles report conflicts and preserve existing items in merge mode", () => {
  const current = {
    promptcraft_library: [{ id: "lib-1", title: "Existing" }],
    promptcraft_workflows: [{ id: "wf-1", name: "Existing WF", steps: ["improve"] }],
    memoryProjects: [],
    memoryEntries: [],
    promptcraft_frameworks: [],
    emailStyles: [],
    history: []
  };
  const incoming = {
    promptcraft_library: [
      { id: "lib-1", title: "Updated Existing" },
      { id: "lib-2", title: "New Prompt" }
    ],
    promptcraft_workflows: [
      { id: "wf-1", name: "Conflicting WF", steps: ["shorten"] },
      { id: "wf-2", name: "Release Checklist", steps: ["improve", "expand"] }
    ],
    memoryProjects: [],
    memoryEntries: [],
    promptcraft_frameworks: [],
    emailStyles: [],
    history: []
  };

  const preview = previewBundleMerge(incoming, current);
  assert.equal(preview.totalIncoming, 4);
  assert.equal(preview.totalNew, 2);
  assert.equal(preview.totalConflicts, 2);

  const merged = mergeBundles(current, incoming, "merge");
  assert.equal(merged.promptcraft_library.length, 2);
  assert.equal(merged.promptcraft_library[0].title, "Existing");
  assert.equal(merged.promptcraft_workflows.length, 2);
  assert.equal(merged.promptcraft_workflows[1].name, "Release Checklist");

  const replaced = mergeBundles(current, incoming, "replace");
  assert.equal(replaced.promptcraft_library[0].title, "Updated Existing");
  assert.equal(replaced.promptcraft_workflows[0].name, "Conflicting WF");
});
