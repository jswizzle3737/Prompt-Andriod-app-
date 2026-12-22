"use strict";

export const MAX_WORKFLOW_STEPS = 6;

export const QUICK_ACTIONS = [
  { id: "improve", label: "Improve", desc: "Clarify the task while keeping simple prompts short." },
  { id: "shorten", label: "Shorten", desc: "Cut filler and repetition safely." },
  { id: "expand", label: "Expand", desc: "Add constraints, edge cases, and output structure." },
  { id: "grammar", label: "Fix grammar", desc: "Fix typos and spelling without changing meaning." },
  { id: "professional", label: "Professional", desc: "Direct, clear executive tone." },
  { id: "friendly", label: "Friendly", desc: "Warm, natural wording." },
  { id: "legal", label: "Legal review", desc: "Neutral GC Review with clause checks and risk rank." },
  { id: "technical", label: "Technical", desc: "Specify interfaces, edge cases, and tests." }
];

export const DEFAULT_WORKFLOWS = [
  { id: "review", name: "Legal review", steps: ["grammar", "improve", "legal"], isDefault: true },
  { id: "brief", name: "Professional brief", steps: ["shorten", "professional"], isDefault: true },
  { id: "tech-spec", name: "Technical spec", steps: ["improve", "technical", "expand"], isDefault: true }
];

const VALID_ACTION_IDS = new Set(QUICK_ACTIONS.map((a) => a.id));

export function quickActionLabel(actionId) {
  const hit = QUICK_ACTIONS.find((a) => a.id === actionId);
  if (hit) return hit.label;
  const str = typeof actionId === "string" ? actionId.trim() : "";
  return str ? str.charAt(0).toUpperCase() + str.slice(1) : "Step";
}

export function sanitizeWorkflowSteps(steps) {
  if (!Array.isArray(steps)) return [];
  const cleaned = [];
  for (const raw of steps) {
    if (typeof raw !== "string") continue;
    const id = raw.trim().toLowerCase();
    if (VALID_ACTION_IDS.has(id)) {
      cleaned.push(id);
      if (cleaned.length >= MAX_WORKFLOW_STEPS) break;
    }
  }
  return cleaned;
}

export function scorePrompt(text) {
  const clean = typeof text === "string" ? text.trim() : "";
  if (!clean) {
    return { score: 0, hits: [], missed: ["Role", "Goal", "Constraints", "Format", "Context"] };
  }
  const lower = clean.toLowerCase();
  const words = clean.split(/\s+/).filter(Boolean).length;

  const checks = [
    { name: "Role", ok: /\b(act as|you are|role:|as a senior|expert|specialist|counsel|engineer)\b/i.test(clean), pts: 20 },
    { name: "Goal", ok: words >= 6 && /\b(create|write|build|analyze|summarize|fix|design|explain|compare|draft|generate|review|list|outline|deliver|produce)\b/i.test(clean), pts: 25 },
    { name: "Context", ok: words >= 20 || /\b(context:|background|audience|for a|given|using|scope)\b/i.test(clean), pts: 20 },
    { name: "Constraints", ok: /\b(constraint|avoid|must|never|only|limit|under \d+|no more than|edge case|preserve|do not|assume)\b/i.test(clean), pts: 20 },
    { name: "Format", ok: /\b(format:|json|markdown|table|bullet|steps|checklist|concise|sections|code|summary)\b/i.test(clean), pts: 15 }
  ];

  const vagueMatches = (lower.match(/\b(stuff|things|good|nice|better|somehow|maybe|etc)\b/g) || []).length;
  let score = checks.reduce((sum, c) => sum + (c.ok ? c.pts : 0), 0) - Math.min(vagueMatches * 4, 16);
  score = Math.max(0, Math.min(100, score));

  return {
    score,
    hits: checks.filter((c) => c.ok).map((c) => c.name),
    missed: checks.filter((c) => !c.ok).map((c) => c.name)
  };
}

function normalizeWhitespace(text) {
  return String(text || "")
    .replace(/\r\n/g, "\n")
    .replace(/[ \t]+\n/g, "\n")
    .replace(/\n{3,}/g, "\n\n")
    .trim();
}

function stripFillerWords(text) {
  return text
    .replace(/\b(please\s+just|basically|actually|kind of|sort of|really\s+really|in order to)\b/gi, (m) =>
      m.toLowerCase() === "in order to" ? "to" : ""
    )
    .replace(/[ \t]{2,}/g, " ")
    .trim();
}

function fixBasicGrammar(text) {
  let out = normalizeWhitespace(text);
  out = out.replace(/\bi\b/g, "I");
  out = out.replace(/\b(dont|cant|wont|doesnt|isnt|arent|shouldnt)\b/gi, (w) => {
    const map = {
      dont: "don't",
      cant: "can't",
      wont: "won't",
      doesnt: "doesn't",
      isnt: "isn't",
      arent: "aren't",
      shouldnt: "shouldn't"
    };
    const key = w.toLowerCase();
    const fixed = map[key] || w;
    return w[0] === w[0].toUpperCase() ? fixed[0].toUpperCase() + fixed.slice(1) : fixed;
  });
  if (out && !/[.!?:\n]$/.test(out)) {
    out += ".";
  }
  if (out && /^[a-z]/.test(out)) {
    out = out[0].toUpperCase() + out.slice(1);
  }
  return out;
}

function ensureSection(text, heading, body) {
  const re = new RegExp(`^${heading.replace(/[.*+?^${}()|[\]\\]/g, "\\$&")}:`, "im");
  if (re.test(text)) return text;
  return `${text}\n\n${heading}:\n${body}`;
}

function setOrUpgradeRole(text, roleLine, overwriteExisting = false) {
  if (/^Role:\s*.+/im.test(text)) {
    return overwriteExisting ? text.replace(/^Role:\s*.+/im, `Role: ${roleLine}`) : text;
  }
  if (/^Task:\s*/im.test(text)) {
    return `Role: ${roleLine}\n\n${text}`;
  }
  return `Role: ${roleLine}\n\nTask:\n${text}`;
}

export function applyQuickActionOffline(input, actionId) {
  const clean = normalizeWhitespace(input);
  if (!clean) return "";

  switch (actionId) {
    case "grammar":
      return fixBasicGrammar(clean);

    case "shorten": {
      const tighter = stripFillerWords(clean)
        .split("\n")
        .map((line) => line.trim())
        .filter(Boolean)
        .join("\n");
      return ensureSection(
        tighter,
        "Format",
        "- Keep the response concise and direct with zero filler."
      );
    }

    case "improve": {
      let out = fixBasicGrammar(stripFillerWords(clean));
      out = setOrUpgradeRole(out, "Act as a senior domain specialist.", false);
      out = ensureSection(
        out,
        "Constraints",
        "- State key assumptions explicitly instead of guessing.\n- Preserve all concrete facts, names, and requirements."
      );
      return out;
    }

    case "expand": {
      let out = clean;
      out = ensureSection(
        out,
        "Constraints & Edge Cases",
        "- Cover boundary conditions, trade-offs, and failure modes.\n- Do not omit required verification steps."
      );
      out = ensureSection(
        out,
        "Output Format",
        "- Organize into clear Markdown sections with an actionable checklist at the end."
      );
      return out;
    }

    case "professional": {
      let out = fixBasicGrammar(stripFillerWords(clean));
      out = ensureSection(
        out,
        "Tone & Style",
        "- Use clear, direct executive language.\n- Lead with decisions, business impact, and prioritized next steps."
      );
      return out;
    }

    case "friendly": {
      let out = fixBasicGrammar(clean);
      out = ensureSection(
        out,
        "Tone & Style",
        "- Use warm, approachable, natural language.\n- Keep explanations easy to follow without jargon."
      );
      return out;
    }

    case "legal": {
      let out = setOrUpgradeRole(
        clean,
        "Act as neutral General Counsel conducting a structured legal review.",
        true
      );
      out = ensureSection(
        out,
        "Legal Review Checks",
        "- Flag missing facts, jurisdiction gaps, and ambiguous obligations.\n- Reference specific clauses, rank practical risks (High/Medium/Low), and never invent authority or citations."
      );
      return out;
    }

    case "technical": {
      let out = setOrUpgradeRole(clean, "Act as a staff software engineer.", true);
      out = ensureSection(
        out,
        "Technical Requirements",
        "- Specify exact interfaces, data models, and error handling.\n- Include concrete edge cases and deterministic unit tests."
      );
      return out;
    }

    default:
      return clean;
  }
}

export function runWorkflowOffline(draft, workflow) {
  const steps = sanitizeWorkflowSteps(workflow?.steps);
  const startText = normalizeWhitespace(draft);
  if (!startText) {
    return { output: "", stepsApplied: [], stepTrace: [] };
  }
  if (steps.length === 0) {
    return { output: startText, stepsApplied: [], stepTrace: [] };
  }

  let current = startText;
  const stepTrace = [];
  for (const stepId of steps) {
    current = applyQuickActionOffline(current, stepId);
    stepTrace.push({
      stepId,
      label: quickActionLabel(stepId),
      score: scorePrompt(current).score
    });
  }

  return {
    output: current,
    stepsApplied: steps,
    stepTrace
  };
}

export function computeWordDiff(beforeText, afterText) {
  const tokenize = (s) => (typeof s === "string" && s.length ? s.split(/(\s+)/).filter((t) => t.length > 0) : []);
  const a = tokenize(beforeText);
  const b = tokenize(afterText);

  if (a.length === 0 && b.length === 0) {
    return { segments: [], stats: { addedWords: 0, removedWords: 0, unchangedWords: 0 } };
  }

  // Guard huge inputs against O(N*M) blowup
  if (a.length * b.length > 160000) {
    const segments = [];
    if (beforeText) segments.push({ op: "delete", text: beforeText });
    if (afterText) segments.push({ op: "insert", text: afterText });
    const countWords = (arr) => arr.filter((t) => /\S/.test(t)).length;
    return {
      segments,
      stats: { addedWords: countWords(b), removedWords: countWords(a), unchangedWords: 0 }
    };
  }

  const n = a.length;
  const m = b.length;
  const dp = Array.from({ length: n + 1 }, () => new Uint32Array(m + 1));

  for (let i = n - 1; i >= 0; i--) {
    for (let j = m - 1; j >= 0; j--) {
      if (a[i] === b[j]) {
        dp[i][j] = dp[i + 1][j + 1] + 1;
      } else {
        dp[i][j] = dp[i + 1][j] >= dp[i][j + 1] ? dp[i + 1][j] : dp[i][j + 1];
      }
    }
  }

  const raw = [];
  let i = 0;
  let j = 0;
  while (i < n && j < m) {
    if (a[i] === b[j]) {
      raw.push({ op: "equal", text: a[i] });
      i++;
      j++;
    } else if (dp[i + 1][j] >= dp[i][j + 1]) {
      raw.push({ op: "delete", text: a[i] });
      i++;
    } else {
      raw.push({ op: "insert", text: b[j] });
      j++;
    }
  }
  while (i < n) raw.push({ op: "delete", text: a[i++] });
  while (j < m) raw.push({ op: "insert", text: b[j++] });

  const segments = [];
  let addedWords = 0;
  let removedWords = 0;
  let unchangedWords = 0;

  for (const seg of raw) {
    const isWord = /\S/.test(seg.text);
    if (isWord) {
      if (seg.op === "insert") addedWords++;
      else if (seg.op === "delete") removedWords++;
      else unchangedWords++;
    }
    const prev = segments[segments.length - 1];
    if (prev && prev.op === seg.op) {
      prev.text += seg.text;
    } else {
      segments.push({ op: seg.op, text: seg.text });
    }
  }

  return {
    segments,
    stats: { addedWords, removedWords, unchangedWords }
  };
}

const BUNDLE_CATEGORIES = [
  { key: "promptcraft_library", label: "Prompts" },
  { key: "promptcraft_workflows", label: "Workflows" },
  { key: "memoryProjects", label: "Memory Projects" },
  { key: "memoryEntries", label: "Memory Notes" },
  { key: "promptcraft_frameworks", label: "Frameworks" },
  { key: "emailStyles", label: "Email Styles" },
  { key: "history", label: "History" }
];

export function previewBundleMerge(incomingBundle, currentBundle) {
  const categories = [];
  let totalIncoming = 0;
  let totalNew = 0;
  let totalConflicts = 0;

  for (const cat of BUNDLE_CATEGORIES) {
    const incoming = Array.isArray(incomingBundle?.[cat.key]) ? incomingBundle[cat.key] : [];
    const existing = Array.isArray(currentBundle?.[cat.key]) ? currentBundle[cat.key] : [];
    if (incoming.length === 0) continue;

    const existingIds = new Set(existing.map((item) => item?.id).filter(Boolean));
    let newCount = 0;
    let conflictCount = 0;
    for (const item of incoming) {
      if (item?.id && existingIds.has(item.id)) conflictCount++;
      else newCount++;
    }

    categories.push({
      key: cat.key,
      label: cat.label,
      incomingCount: incoming.length,
      newCount,
      conflictCount
    });
    totalIncoming += incoming.length;
    totalNew += newCount;
    totalConflicts += conflictCount;
  }

  return { categories, totalIncoming, totalNew, totalConflicts };
}

export function mergeBundles(currentBundle, incomingBundle, mode = "merge") {
  if (mode === "replace") {
    return {
      ...incomingBundle,
      schemaVersion: 2,
      app: "PromptOptimizer",
      exportedAt: Date.now(),
      includesApiKeys: false
    };
  }

  const merged = {
    schemaVersion: 2,
    app: "PromptOptimizer",
    exportedAt: Date.now(),
    includesApiKeys: false
  };

  for (const cat of BUNDLE_CATEGORIES) {
    const existing = Array.isArray(currentBundle?.[cat.key]) ? [...currentBundle[cat.key]] : [];
    const incoming = Array.isArray(incomingBundle?.[cat.key]) ? incomingBundle[cat.key] : [];
    const existingIds = new Set(existing.map((item) => item?.id).filter(Boolean));

    for (const item of incoming) {
      if (!item || typeof item !== "object") continue;
      if (item.id && existingIds.has(item.id)) {
        continue;
      }
      existing.push(item);
      if (item.id) existingIds.add(item.id);
    }
    merged[cat.key] = existing;
  }

  return merged;
}
