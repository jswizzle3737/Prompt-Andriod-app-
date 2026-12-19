"use strict";

const MAX_FILE_BYTES = 10 * 1024 * 1024;
const VAR_PATTERN = /\{\{\s*([a-zA-Z0-9_.\- ]+?)\s*\}\}/g;

const state = {
  activeTab: "library",
  search: "",
  bundle: {
    schemaVersion: 2,
    app: "PromptOptimizer",
    exportedAt: Date.now(),
    includesApiKeys: false,
    promptcraft_library: [],
    promptcraft_frameworks: [],
    memoryProjects: [],
    memoryEntries: [],
    emailStyles: [],
    history: []
  }
};

const els = {
  fileInput: document.getElementById("bundleFileInput"),
  exportBtn: document.getElementById("exportBtn"),
  dropZone: document.getElementById("dropZone"),
  statusText: document.getElementById("statusText"),
  statLibrary: document.getElementById("statLibrary"),
  statProjects: document.getElementById("statProjects"),
  statMemories: document.getElementById("statMemories"),
  statFrameworks: document.getElementById("statFrameworks"),
  statStyles: document.getElementById("statStyles"),
  statHistory: document.getElementById("statHistory"),
  contentList: document.getElementById("contentList"),
  searchInput: document.getElementById("searchInput"),
  addPromptForm: document.getElementById("addPromptForm"),
  newTitle: document.getElementById("newTitle"),
  newLabels: document.getElementById("newLabels"),
  newBody: document.getElementById("newBody")
};

function asArray(value) {
  return Array.isArray(value) ? value : [];
}

function asString(value, fallback = "") {
  return typeof value === "string" ? value : fallback;
}

function setStatus(message, isError = false) {
  els.statusText.textContent = message;
  els.statusText.classList.toggle("is-error", isError);
}

function normalizeBundle(raw) {
  if (!raw || typeof raw !== "object" || Array.isArray(raw)) {
    throw new Error("Expected a JSON object representing a PromptOptimizer backup.");
  }

  if (raw.encrypted === true || typeof raw.ciphertext === "string") {
    throw new Error("Encrypted backups must be decrypted inside the Android app before viewing here.");
  }

  return {
    schemaVersion: 2,
    app: "PromptOptimizer",
    exportedAt: typeof raw.exportedAt === "number" ? raw.exportedAt : Date.now(),
    includesApiKeys: false,
    promptcraft_library: asArray(raw.promptcraft_library ?? raw.library),
    promptcraft_frameworks: asArray(raw.promptcraft_frameworks ?? raw.frameworks),
    memoryProjects: asArray(raw.memoryProjects ?? raw.projects),
    memoryEntries: asArray(raw.memoryEntries ?? raw.memories),
    emailStyles: asArray(raw.emailStyles ?? raw.emailStyle),
    history: asArray(raw.history)
  };
}

function extractVariables(text) {
  const seen = new Set();
  const matches = [];
  for (const match of asString(text).matchAll(VAR_PATTERN)) {
    const name = match[1].trim();
    if (name && !seen.has(name)) {
      seen.add(name);
      matches.push(name);
    }
  }
  return matches;
}

function applyVariables(text, values) {
  return asString(text).replace(VAR_PATTERN, (_, rawName) => {
    const key = rawName.trim();
    const val = values[key];
    return typeof val === "string" && val.length > 0 ? val : `{{${key}}}`;
  });
}

function hasAnyItems() {
  const b = state.bundle;
  return (
    b.promptcraft_library.length +
    b.promptcraft_frameworks.length +
    b.memoryProjects.length +
    b.memoryEntries.length +
    b.emailStyles.length +
    b.history.length > 0
  );
}

function updateStats() {
  const b = state.bundle;
  els.statLibrary.textContent = String(b.promptcraft_library.length);
  els.statProjects.textContent = String(b.memoryProjects.length);
  els.statMemories.textContent = String(b.memoryEntries.length);
  els.statFrameworks.textContent = String(b.promptcraft_frameworks.length);
  els.statStyles.textContent = String(b.emailStyles.length);
  els.statHistory.textContent = String(b.history.length);
  els.exportBtn.disabled = !hasAnyItems();
}

function createEl(tag, className, text) {
  const node = document.createElement(tag);
  if (className) node.className = className;
  if (text !== undefined) node.textContent = text;
  return node;
}

function copyText(text, button) {
  if (!navigator.clipboard) {
    setStatus("Clipboard API unavailable in this browser context.", true);
    return;
  }
  navigator.clipboard.writeText(text).then(() => {
    const original = button.textContent;
    button.textContent = "Copied";
    setTimeout(() => {
      button.textContent = original;
    }, 1200);
  }).catch(() => {
    setStatus("Could not copy to clipboard.", true);
  });
}

function renderEmpty(message) {
  els.contentList.replaceChildren(createEl("div", "empty-state", message));
}

function matchesQuery(fields) {
  const q = state.search.trim().toLowerCase();
  if (!q) return true;
  return fields.some((f) => asString(f).toLowerCase().includes(q));
}

function renderLibrary() {
  const items = state.bundle.promptcraft_library.filter((entry) =>
    matchesQuery([entry?.title, entry?.text, asArray(entry?.labels).join(" "), entry?.framework])
  );
  if (!items.length) {
    renderEmpty("No prompt library entries match. Import a backup JSON or add one below.");
    return;
  }

  const fragment = document.createDocumentFragment();
  for (const entry of items) {
    const card = createEl("article", "card");
    const head = createEl("div", "card-head");
    head.appendChild(createEl("h3", "card-title", asString(entry?.title, "Untitled Prompt")));

    const copyBtn = createEl("button", "btn btn-secondary btn-sm", "Copy");
    copyBtn.type = "button";
    head.appendChild(copyBtn);
    card.appendChild(head);

    const labels = asArray(entry?.labels).filter((l) => typeof l === "string" && l.trim());
    if (labels.length || entry?.framework) {
      const chipRow = createEl("div", "chip-row");
      if (entry?.framework) chipRow.appendChild(createEl("span", "chip", asString(entry.framework)));
      for (const label of labels) {
        chipRow.appendChild(createEl("span", "chip", label));
      }
      card.appendChild(chipRow);
    }

    const rawText = asString(entry?.text);
    const bodyEl = createEl("pre", "prompt-body", rawText);
    const vars = extractVariables(rawText);
    const varValues = {};

    if (vars.length) {
      const varContainer = createEl("div", "var-fields");
      for (const name of vars) {
        const input = createEl("input", "var-input");
        input.type = "text";
        input.placeholder = `Fill {{${name}}}`;
        input.setAttribute("aria-label", `Value for ${name}`);
        input.addEventListener("input", () => {
          varValues[name] = input.value;
          bodyEl.textContent = applyVariables(rawText, varValues);
        });
        varContainer.appendChild(input);
      }
      card.appendChild(varContainer);
    }

    copyBtn.addEventListener("click", () => {
      copyText(applyVariables(rawText, varValues), copyBtn);
    });

    card.appendChild(bodyEl);
    fragment.appendChild(card);
  }
  els.contentList.replaceChildren(fragment);
}

function renderMemories() {
  const projectNames = new Map(
    state.bundle.memoryProjects.map((p) => [asString(p?.id), asString(p?.name, "Project")])
  );
  const items = state.bundle.memoryEntries.filter((entry) =>
    matchesQuery([entry?.title, entry?.text, entry?.type, projectNames.get(asString(entry?.projectId))])
  );
  if (!items.length) {
    renderEmpty("No project memory entries match.");
    return;
  }

  const fragment = document.createDocumentFragment();
  for (const entry of items) {
    const card = createEl("article", "card");
    card.appendChild(createEl("h3", "card-title", asString(entry?.title, "Memory Note")));
    const chipRow = createEl("div", "chip-row");
    const projectName = projectNames.get(asString(entry?.projectId));
    if (projectName) chipRow.appendChild(createEl("span", "chip", projectName));
    if (entry?.type) chipRow.appendChild(createEl("span", "chip", asString(entry.type)));
    if (entry?.isPrivate === true) chipRow.appendChild(createEl("span", "chip", "Private"));
    card.appendChild(chipRow);
    card.appendChild(createEl("pre", "prompt-body", asString(entry?.text)));
    fragment.appendChild(card);
  }
  els.contentList.replaceChildren(fragment);
}

function renderFrameworks() {
  const items = state.bundle.promptcraft_frameworks.filter((fw) =>
    matchesQuery([fw?.name, fw?.tagline, fw?.template])
  );
  if (!items.length) {
    renderEmpty("No frameworks found in this bundle.");
    return;
  }

  const fragment = document.createDocumentFragment();
  for (const fw of items) {
    const card = createEl("article", "card");
    const label = `${asString(fw?.emoji)} ${asString(fw?.name, "Framework")}`.trim();
    card.appendChild(createEl("h3", "card-title", label));
    if (fw?.tagline) card.appendChild(createEl("p", "hint", asString(fw.tagline)));
    card.appendChild(createEl("pre", "prompt-body", asString(fw?.template || fw?.systemPrompt)));
    fragment.appendChild(card);
  }
  els.contentList.replaceChildren(fragment);
}

function renderStyles() {
  const items = state.bundle.emailStyles.filter((s) =>
    matchesQuery([s?.name, s?.instructions])
  );
  if (!items.length) {
    renderEmpty("No email style presets found in this bundle.");
    return;
  }

  const fragment = document.createDocumentFragment();
  for (const style of items) {
    const card = createEl("article", "card");
    card.appendChild(createEl("h3", "card-title", asString(style?.name, "Style Preset")));
    card.appendChild(createEl("pre", "prompt-body", asString(style?.instructions)));
    fragment.appendChild(card);
  }
  els.contentList.replaceChildren(fragment);
}

function renderHistory() {
  const items = state.bundle.history.filter((h) =>
    matchesQuery([h?.original, h?.optimized, h?.frameworkName, h?.engineId])
  );
  if (!items.length) {
    renderEmpty("No redacted history entries found in this bundle.");
    return;
  }

  const fragment = document.createDocumentFragment();
  for (const h of items) {
    const card = createEl("article", "card");
    const head = createEl("div", "card-head");
    head.appendChild(createEl("h3", "card-title", asString(h?.frameworkName, "Optimization")));
    const copyBtn = createEl("button", "btn btn-secondary btn-sm", "Copy");
    copyBtn.type = "button";
    const optimized = asString(h?.optimized);
    copyBtn.addEventListener("click", () => copyText(optimized, copyBtn));
    head.appendChild(copyBtn);
    card.appendChild(head);

    const chipRow = createEl("div", "chip-row");
    if (h?.engineId) chipRow.appendChild(createEl("span", "chip", asString(h.engineId)));
    if (typeof h?.score === "number") chipRow.appendChild(createEl("span", "chip", `Score ${h.score}`));
    card.appendChild(chipRow);
    card.appendChild(createEl("pre", "prompt-body", optimized));
    fragment.appendChild(card);
  }
  els.contentList.replaceChildren(fragment);
}

function render() {
  updateStats();
  switch (state.activeTab) {
    case "memories":
      renderMemories();
      break;
    case "frameworks":
      renderFrameworks();
      break;
    case "styles":
      renderStyles();
      break;
    case "history":
      renderHistory();
      break;
    default:
      renderLibrary();
      break;
  }
}

async function handleFile(file) {
  if (!file) return;
  if (file.size > MAX_FILE_BYTES) {
    setStatus("File is too large (max 10 MB).", true);
    return;
  }
  try {
    const text = await file.text();
    const parsed = JSON.parse(text);
    state.bundle = normalizeBundle(parsed);
    const total =
      state.bundle.promptcraft_library.length +
      state.bundle.memoryEntries.length +
      state.bundle.promptcraft_frameworks.length +
      state.bundle.emailStyles.length +
      state.bundle.history.length;
    setStatus(`Loaded ${file.name} (${total} items, parsed locally).`);
    render();
  } catch (err) {
    setStatus(err instanceof Error ? err.message : "Invalid JSON backup file.", true);
  }
}

els.fileInput.addEventListener("change", () => {
  const file = els.fileInput.files?.[0];
  handleFile(file);
  els.fileInput.value = "";
});

for (const eventName of ["dragenter", "dragover"]) {
  els.dropZone.addEventListener(eventName, (event) => {
    event.preventDefault();
    els.dropZone.classList.add("is-dragover");
  });
}

for (const eventName of ["dragleave", "drop"]) {
  els.dropZone.addEventListener(eventName, (event) => {
    event.preventDefault();
    els.dropZone.classList.remove("is-dragover");
  });
}

els.dropZone.addEventListener("drop", (event) => {
  const file = event.dataTransfer?.files?.[0];
  handleFile(file);
});

document.querySelectorAll(".tab").forEach((tab) => {
  tab.addEventListener("click", () => {
    state.activeTab = tab.dataset.tab || "library";
    document.querySelectorAll(".tab").forEach((btn) => {
      const selected = btn === tab;
      btn.classList.toggle("is-active", selected);
      btn.setAttribute("aria-selected", String(selected));
    });
    render();
  });
});

els.searchInput.addEventListener("input", () => {
  state.search = els.searchInput.value;
  render();
});

els.addPromptForm.addEventListener("submit", (event) => {
  event.preventDefault();
  const title = els.newTitle.value.trim();
  const text = els.newBody.value.trim();
  if (!title || !text) return;

  const labels = els.newLabels.value
    .split(",")
    .map((s) => s.trim())
    .filter(Boolean);

  const now = Date.now();
  const id = typeof crypto !== "undefined" && crypto.randomUUID
    ? crypto.randomUUID()
    : `prompt-${now}`;

  state.bundle.promptcraft_library.unshift({
    id,
    title,
    text,
    original: "",
    labels,
    framework: "",
    engine: "companion-web",
    createdAt: now,
    updatedAt: now
  });

  els.addPromptForm.reset();
  state.activeTab = "library";
  document.querySelectorAll(".tab").forEach((btn) => {
    const selected = btn.dataset.tab === "library";
    btn.classList.toggle("is-active", selected);
    btn.setAttribute("aria-selected", String(selected));
  });
  setStatus(`Added "${title}" to your local bundle draft.`);
  render();
});

els.exportBtn.addEventListener("click", () => {
  const payload = {
    ...state.bundle,
    schemaVersion: 2,
    app: "PromptOptimizer",
    exportedAt: Date.now(),
    includesApiKeys: false
  };
  const blob = new Blob([JSON.stringify(payload, null, 2)], { type: "application/json" });
  const url = URL.createObjectURL(blob);
  const link = document.createElement("a");
  link.href = url;
  link.download = `promptoptimizer-backup-v2-${new Date().toISOString().slice(0, 10)}.json`;
  document.body.appendChild(link);
  link.click();
  link.remove();
  URL.revokeObjectURL(url);
  setStatus("Exported BackupBundleV2 JSON.");
});

render();
