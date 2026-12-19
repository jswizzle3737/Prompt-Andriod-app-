"use strict";

const MAX_FILE_BYTES = 10 * 1024 * 1024;
const STORAGE_KEY = "promptoptimizer_companion_v2";
const THEME_KEY = "promptoptimizer_companion_theme";
const VAR_PATTERN = /\{\{\s*([a-zA-Z0-9_.\- ]+?)\s*\}\}/g;

const BUILTIN_FRAMEWORKS = [
  {
    id: "rtcf",
    name: "RTCF",
    emoji: "🎯",
    tagline: "Role · Task · Context · Format",
    template: "Role: Act as a senior domain specialist.\n\nTask:\n{{prompt}}\n\nContext & Constraints:\n- Preserve all concrete requirements and edge cases.\n- State assumptions clearly instead of guessing.\n\nOutput Format:\nProvide a concise, well-structured response with actionable steps."
  },
  {
    id: "care",
    name: "CARE",
    emoji: "🧭",
    tagline: "Context · Action · Result · Example",
    template: "Context:\nYou are assisting on a high-precision workflow.\n\nAction:\n{{prompt}}\n\nExpected Result:\nDeliver an accurate, directly usable answer with clear rationale.\n\nExample / Verification:\nInclude a brief example or verification checklist."
  },
  {
    id: "spec",
    name: "Tech Spec",
    emoji: "🛠️",
    tagline: "Goal · Architecture · Edge Cases · Tests",
    template: "Goal:\n{{prompt}}\n\nRequirements:\n1. Outline the architecture and trade-offs.\n2. Handle failure modes and boundary conditions.\n3. Include concrete verification steps or tests."
  }
];

function emptyBundle() {
  return {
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
  };
}

const state = {
  activeTab: "library",
  search: "",
  libraryFilter: "all",
  memoryProjectFilter: "all",
  editingTarget: null,
  bundle: loadSavedBundle()
};

const els = {
  fileInput: document.getElementById("bundleFileInput"),
  exportBtn: document.getElementById("exportBtn"),
  resetDraftBtn: document.getElementById("resetDraftBtn"),
  themeToggleBtn: document.getElementById("themeToggleBtn"),
  dropZone: document.getElementById("dropZone"),
  statusText: document.getElementById("statusText"),
  statLibrary: document.getElementById("statLibrary"),
  statPinned: document.getElementById("statPinned"),
  statMemories: document.getElementById("statMemories"),
  statFrameworks: document.getElementById("statFrameworks"),
  statStyles: document.getElementById("statStyles"),
  statHistory: document.getElementById("statHistory"),
  contentList: document.getElementById("contentList"),
  subFilterBar: document.getElementById("subFilterBar"),
  editorPanel: document.getElementById("editorPanel"),
  sandboxPanel: document.getElementById("sandboxPanel"),
  sandboxDraft: document.getElementById("sandboxDraft"),
  sandboxOutput: document.getElementById("sandboxOutput"),
  sandboxFramework: document.getElementById("sandboxFramework"),
  sandboxScoreBadge: document.getElementById("sandboxScoreBadge"),
  sandboxTraits: document.getElementById("sandboxTraits"),
  sandboxRunBtn: document.getElementById("sandboxRunBtn"),
  sandboxCopyBtn: document.getElementById("sandboxCopyBtn"),
  sandboxSaveBtn: document.getElementById("sandboxSaveBtn"),
  searchInput: document.getElementById("searchInput"),
  newItemBtn: document.getElementById("newItemBtn")
};

function asArray(value) {
  return Array.isArray(value) ? value : [];
}

function asString(value, fallback = "") {
  return typeof value === "string" ? value : fallback;
}

function makeId(prefix) {
  if (typeof crypto !== "undefined" && crypto.randomUUID) {
    return `${prefix}_${crypto.randomUUID().slice(0, 10)}`;
  }
  return `${prefix}_${Date.now().toString(36)}`;
}

function loadSavedBundle() {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) return emptyBundle();
    return normalizeBundle(JSON.parse(raw));
  } catch {
    return emptyBundle();
  }
}

function persistBundle() {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(state.bundle));
  } catch {
    // Ignore quota errors in restricted browsing modes
  }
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
    throw new Error("Encrypted backups must be decrypted inside the Android app before editing here.");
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

function scorePrompt(text) {
  const clean = asString(text).trim();
  if (!clean) return { score: 0, hits: [], missed: ["Role", "Goal", "Constraints", "Format", "Context"] };
  const lower = clean.toLowerCase();
  const words = clean.split(/\s+/).filter(Boolean).length;

  const checks = [
    { name: "Role", ok: /\b(act as|you are|role:|as a senior|expert|specialist)\b/i.test(clean), pts: 20 },
    { name: "Goal", ok: words >= 8 && /\b(create|write|build|analyze|summarize|fix|design|explain|compare|draft|generate|review|list)\b/i.test(clean), pts: 25 },
    { name: "Context", ok: words >= 20 || /\b(context:|background|audience|for a|given|using)\b/i.test(clean), pts: 20 },
    { name: "Constraints", ok: /\b(constraint|avoid|must|never|only|limit|under \d+|no more than|edge case|preserve)\b/i.test(clean), pts: 20 },
    { name: "Format", ok: /\b(format:|json|markdown|table|bullet|steps|checklist|concise|sections|code)\b/i.test(clean), pts: 15 }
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

function isPinned(entry) {
  return asArray(entry?.labels).some((l) => asString(l).toLowerCase() === "favorite");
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

function matchesQuery(fields) {
  const q = state.search.trim().toLowerCase();
  if (!q) return true;
  return fields.some((f) => asString(f).toLowerCase().includes(q));
}

function updateStats() {
  const b = state.bundle;
  const pinnedCount = b.promptcraft_library.filter(isPinned).length;
  els.statLibrary.textContent = String(b.promptcraft_library.length);
  els.statPinned.textContent = String(pinnedCount);
  els.statMemories.textContent = String(b.memoryEntries.length);
  els.statFrameworks.textContent = String(b.promptcraft_frameworks.length);
  els.statStyles.textContent = String(b.emailStyles.length);
  els.statHistory.textContent = String(b.history.length);
  els.exportBtn.disabled = !hasAnyItems();
}

function renderEmpty(message) {
  els.contentList.replaceChildren(createEl("div", "empty-state", message));
}

function closeEditor() {
  state.editingTarget = null;
  els.editorPanel.classList.add("is-hidden");
  els.editorPanel.replaceChildren();
}

function openEditor(type, item = null) {
  state.editingTarget = { type, item };
  els.editorPanel.classList.remove("is-hidden");
  const form = createEl("form", "editor-form");

  const heading = createEl("div", "card-head");
  const titleMap = {
    library: item ? "Edit Prompt Template" : "New Prompt Template",
    memories: item ? "Edit Memory Note" : "New Memory Note",
    project: "New Memory Project",
    frameworks: item ? "Edit Framework" : "New Custom Framework",
    styles: item ? "Edit Email Style Preset" : "New Email Style Preset"
  };
  heading.appendChild(createEl("h2", "", titleMap[type] || "Edit Entry"));
  const closeBtn = createEl("button", "btn btn-secondary btn-sm", "Close");
  closeBtn.type = "button";
  closeBtn.addEventListener("click", closeEditor);
  heading.appendChild(closeBtn);
  form.appendChild(heading);

  if (type === "library") {
    const row = createEl("div", "form-row");
    const titleInput = createEl("input");
    titleInput.type = "text";
    titleInput.required = true;
    titleInput.maxLength = 120;
    titleInput.placeholder = "Title (e.g. PR Code Review)";
    titleInput.value = asString(item?.title);

    const labelsInput = createEl("input");
    labelsInput.type = "text";
    labelsInput.maxLength = 120;
    labelsInput.placeholder = "Labels (comma-separated, e.g. Favorite, Coding)";
    labelsInput.value = asArray(item?.labels).join(", ");
    row.append(titleInput, labelsInput);

    const bodyInput = createEl("textarea");
    bodyInput.rows = 5;
    bodyInput.required = true;
    bodyInput.maxLength = 20000;
    bodyInput.placeholder = "Prompt text. Use {{variable}} placeholders for quick filling on Android and web.";
    bodyInput.value = asString(item?.text);

    const pinWrap = createEl("label", "checkbox-label");
    const pinBox = createEl("input");
    pinBox.type = "checkbox";
    pinBox.checked = isPinned(item);
    pinWrap.append(pinBox, document.createTextNode("Pin as Favorite (shows on Android Home Screen Widget)"));

    const actions = createEl("div", "form-actions");
    const saveBtn = createEl("button", "btn btn-primary", item ? "Save Changes" : "Add to Library");
    saveBtn.type = "submit";
    actions.appendChild(saveBtn);

    form.append(row, bodyInput, pinWrap, actions);
    form.addEventListener("submit", (e) => {
      e.preventDefault();
      const title = titleInput.value.trim();
      const text = bodyInput.value.trim();
      if (!title || !text) return;
      let labels = labelsInput.value.split(",").map((s) => s.trim()).filter(Boolean);
      const hasFav = labels.some((l) => l.toLowerCase() === "favorite");
      if (pinBox.checked && !hasFav) labels = ["Favorite", ...labels];
      if (!pinBox.checked && hasFav) labels = labels.filter((l) => l.toLowerCase() !== "favorite");
      const now = Date.now();
      if (item) {
        item.title = title;
        item.text = text;
        item.labels = labels;
        item.updatedAt = now;
        setStatus(`Updated "${title}".`);
      } else {
        state.bundle.promptcraft_library.unshift({
          id: makeId("lib"),
          title,
          text,
          original: "",
          labels,
          framework: "",
          engine: "companion-web",
          createdAt: now,
          updatedAt: now
        });
        setStatus(`Added "${title}" to Library.`);
      }
      persistBundle();
      closeEditor();
      render();
    });
  } else if (type === "project") {
    const nameInput = createEl("input");
    nameInput.type = "text";
    nameInput.required = true;
    nameInput.maxLength = 70;
    nameInput.placeholder = "Project name (e.g. Android App v3)";
    const actions = createEl("div", "form-actions");
    const saveBtn = createEl("button", "btn btn-primary", "Create Project");
    saveBtn.type = "submit";
    actions.appendChild(saveBtn);
    form.append(nameInput, actions);
    form.addEventListener("submit", (e) => {
      e.preventDefault();
      const name = nameInput.value.trim();
      if (!name) return;
      const now = Date.now();
      state.bundle.memoryProjects.push({ id: makeId("proj"), name, createdAt: now, updatedAt: now });
      persistBundle();
      setStatus(`Created memory project "${name}".`);
      closeEditor();
      render();
    });
  } else if (type === "memories") {
    if (!state.bundle.memoryProjects.length) {
      const now = Date.now();
      state.bundle.memoryProjects.push({ id: makeId("proj"), name: "General", createdAt: now, updatedAt: now });
    }
    const row = createEl("div", "form-row");
    const titleInput = createEl("input");
    titleInput.type = "text";
    titleInput.required = true;
    titleInput.maxLength = 140;
    titleInput.placeholder = "Note title";
    titleInput.value = asString(item?.title);

    const projectSelect = createEl("select", "select-input");
    for (const proj of state.bundle.memoryProjects) {
      const opt = createEl("option", "", asString(proj.name, "Project"));
      opt.value = asString(proj.id);
      if (item && proj.id === item.projectId) opt.selected = true;
      projectSelect.appendChild(opt);
    }
    row.append(titleInput, projectSelect);

    const bodyInput = createEl("textarea");
    bodyInput.rows = 4;
    bodyInput.required = true;
    bodyInput.maxLength = 20000;
    bodyInput.placeholder = "Project context, rules, or decisions (never paste raw API keys).";
    bodyInput.value = asString(item?.text);

    const privWrap = createEl("label", "checkbox-label");
    const privBox = createEl("input");
    privBox.type = "checkbox";
    privBox.checked = item ? item.isPrivate !== false : true;
    privWrap.append(privBox, document.createTextNode("Keep Private (excluded from external AI attachments)"));

    const actions = createEl("div", "form-actions");
    const saveBtn = createEl("button", "btn btn-primary", item ? "Save Note" : "Add Memory Note");
    saveBtn.type = "submit";
    actions.appendChild(saveBtn);
    form.append(row, bodyInput, privWrap, actions);

    form.addEventListener("submit", (e) => {
      e.preventDefault();
      const title = titleInput.value.trim();
      const text = bodyInput.value.trim();
      if (!title || !text) return;
      const now = Date.now();
      if (item) {
        item.title = title;
        item.text = text;
        item.projectId = projectSelect.value;
        item.isPrivate = privBox.checked;
        item.updatedAt = now;
        setStatus(`Updated memory "${title}".`);
      } else {
        state.bundle.memoryEntries.unshift({
          id: makeId("mem"),
          projectId: projectSelect.value,
          title,
          text,
          type: "Note",
          source: "companion-web",
          isPrivate: privBox.checked,
          isArchived: false,
          expiresAt: 0,
          createdAt: now,
          updatedAt: now
        });
        setStatus(`Added memory note "${title}".`);
      }
      persistBundle();
      closeEditor();
      render();
    });
  } else if (type === "frameworks") {
    const row = createEl("div", "form-row");
    const nameInput = createEl("input");
    nameInput.type = "text";
    nameInput.required = true;
    nameInput.maxLength = 60;
    nameInput.placeholder = "Framework name (e.g. Architecture ADR)";
    nameInput.value = asString(item?.name);

    const emojiInput = createEl("input");
    emojiInput.type = "text";
    emojiInput.maxLength = 8;
    emojiInput.placeholder = "Emoji (e.g. 🧩)";
    emojiInput.value = asString(item?.emoji, "🧩");
    row.append(nameInput, emojiInput);

    const taglineInput = createEl("input");
    taglineInput.type = "text";
    taglineInput.maxLength = 140;
    taglineInput.placeholder = "Short tagline";
    taglineInput.value = asString(item?.tagline);

    const templateInput = createEl("textarea");
    templateInput.rows = 5;
    templateInput.required = true;
    templateInput.maxLength = 10000;
    templateInput.placeholder = "Framework template. Use {{prompt}} where the user's input goes.";
    templateInput.value = asString(item?.template || item?.systemPrompt);

    const actions = createEl("div", "form-actions");
    const saveBtn = createEl("button", "btn btn-primary", item ? "Save Framework" : "Add Framework");
    saveBtn.type = "submit";
    actions.appendChild(saveBtn);
    form.append(row, taglineInput, templateInput, actions);

    form.addEventListener("submit", (e) => {
      e.preventDefault();
      const name = nameInput.value.trim();
      const template = templateInput.value.trim();
      if (!name || !template) return;
      if (item) {
        item.name = name;
        item.emoji = emojiInput.value.trim() || "🧩";
        item.tagline = taglineInput.value.trim();
        item.template = template;
        item.systemPrompt = template;
        setStatus(`Updated framework "${name}".`);
      } else {
        state.bundle.promptcraft_frameworks.push({
          id: makeId("fw"),
          name,
          emoji: emojiInput.value.trim() || "🧩",
          tagline: taglineInput.value.trim() || "Custom framework",
          systemPrompt: template,
          template,
          isDefault: false
        });
        setStatus(`Added framework "${name}".`);
      }
      persistBundle();
      closeEditor();
      render();
    });
  } else if (type === "styles") {
    const nameInput = createEl("input");
    nameInput.type = "text";
    nameInput.required = true;
    nameInput.maxLength = 80;
    nameInput.placeholder = "Style name (e.g. Executive Brief)";
    nameInput.value = asString(item?.name);

    const instrInput = createEl("textarea");
    instrInput.rows = 4;
    instrInput.required = true;
    instrInput.maxLength = 6000;
    instrInput.placeholder = "Writing tone, length, and formatting rules for email replies...";
    instrInput.value = asString(item?.instructions);

    const actions = createEl("div", "form-actions");
    const saveBtn = createEl("button", "btn btn-primary", item ? "Save Style" : "Add Style Preset");
    saveBtn.type = "submit";
    actions.appendChild(saveBtn);
    form.append(nameInput, instrInput, actions);

    form.addEventListener("submit", (e) => {
      e.preventDefault();
      const name = nameInput.value.trim();
      const instructions = instrInput.value.trim();
      if (!name || !instructions) return;
      if (item) {
        item.name = name;
        item.instructions = instructions;
        setStatus(`Updated email style "${name}".`);
      } else {
        state.bundle.emailStyles.push({
          id: makeId("style"),
          name,
          instructions,
          samples: []
        });
        setStatus(`Added email style "${name}".`);
      }
      persistBundle();
      closeEditor();
      render();
    });
  }

  els.editorPanel.replaceChildren(form);
  els.editorPanel.scrollIntoView({ behavior: "smooth", block: "nearest" });
}

function renderSubFilters() {
  els.subFilterBar.replaceChildren();
  if (state.activeTab === "library") {
    const pills = [
      ["all", "All Prompts"],
      ["pinned", "★ Pinned (Widget)"],
      ["vars", "{{Variables}}"]
    ];
    for (const [id, label] of pills) {
      const btn = createEl("button", `filter-pill${state.libraryFilter === id ? " is-active" : ""}`, label);
      btn.type = "button";
      btn.addEventListener("click", () => {
        state.libraryFilter = id;
        render();
      });
      els.subFilterBar.appendChild(btn);
    }
  } else if (state.activeTab === "memories") {
    const allBtn = createEl("button", `filter-pill${state.memoryProjectFilter === "all" ? " is-active" : ""}`, "All Projects");
    allBtn.type = "button";
    allBtn.addEventListener("click", () => {
      state.memoryProjectFilter = "all";
      render();
    });
    els.subFilterBar.appendChild(allBtn);

    for (const proj of state.bundle.memoryProjects) {
      const btn = createEl("button", `filter-pill${state.memoryProjectFilter === proj.id ? " is-active" : ""}`, asString(proj.name, "Project"));
      btn.type = "button";
      btn.addEventListener("click", () => {
        state.memoryProjectFilter = proj.id;
        render();
      });
      els.subFilterBar.appendChild(btn);
    }

    const addProjBtn = createEl("button", "btn btn-secondary btn-sm", "+ Project");
    addProjBtn.type = "button";
    addProjBtn.addEventListener("click", () => openEditor("project"));
    els.subFilterBar.appendChild(addProjBtn);
  }
}

function renderLibrary() {
  const items = state.bundle.promptcraft_library
    .filter((entry) => {
      if (state.libraryFilter === "pinned" && !isPinned(entry)) return false;
      if (state.libraryFilter === "vars" && extractVariables(entry?.text).length === 0) return false;
      return matchesQuery([entry?.title, entry?.text, asArray(entry?.labels).join(" "), entry?.framework]);
    })
    .sort((a, b) => Number(isPinned(b)) - Number(isPinned(a)));

  if (!items.length) {
    renderEmpty("No prompts match. Click + New Entry, use Quick Optimizer, or import a backup JSON.");
    return;
  }

  const fragment = document.createDocumentFragment();
  for (const entry of items) {
    const card = createEl("article", "card");
    const head = createEl("div", "card-head");
    const pinned = isPinned(entry);
    const titlePrefix = pinned ? "★ " : "";
    head.appendChild(createEl("h3", "card-title", `${titlePrefix}${asString(entry?.title, "Untitled Prompt")}`));

    const score = scorePrompt(entry?.text).score;
    head.appendChild(createEl("span", "score-badge", `Score ${score}`));
    card.appendChild(head);

    const labels = asArray(entry?.labels).filter((l) => typeof l === "string" && l.trim());
    if (labels.length || entry?.framework) {
      const chipRow = createEl("div", "chip-row");
      if (entry?.framework) chipRow.appendChild(createEl("span", "chip", asString(entry.framework)));
      for (const label of labels) {
        const cls = label.toLowerCase() === "favorite" ? "chip chip-warning" : "chip";
        chipRow.appendChild(createEl("span", cls, label));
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

    card.appendChild(bodyEl);

    const actions = createEl("div", "card-actions");
    const copyBtn = createEl("button", "btn btn-primary btn-sm", "Copy");
    copyBtn.type = "button";
    copyBtn.addEventListener("click", () => copyText(applyVariables(rawText, varValues), copyBtn));

    const pinBtn = createEl("button", "btn btn-secondary btn-sm", pinned ? "Unpin" : "★ Pin");
    pinBtn.type = "button";
    pinBtn.addEventListener("click", () => {
      const cur = asArray(entry.labels).filter((l) => typeof l === "string");
      entry.labels = pinned
        ? cur.filter((l) => l.toLowerCase() !== "favorite")
        : ["Favorite", ...cur];
      entry.updatedAt = Date.now();
      persistBundle();
      setStatus(pinned ? `Unpinned "${entry.title}".` : `Pinned "${entry.title}" for Home Screen Widget.`);
      render();
    });

    const editBtn = createEl("button", "btn btn-secondary btn-sm", "Edit");
    editBtn.type = "button";
    editBtn.addEventListener("click", () => openEditor("library", entry));

    const delBtn = createEl("button", "btn btn-danger btn-sm", "Delete");
    delBtn.type = "button";
    delBtn.addEventListener("click", () => {
      if (!window.confirm(`Delete "${asString(entry?.title, "this prompt")}" from Library?`)) return;
      state.bundle.promptcraft_library = state.bundle.promptcraft_library.filter((x) => x !== entry);
      persistBundle();
      setStatus(`Removed "${entry.title}".`);
      render();
    });

    actions.append(copyBtn, pinBtn, editBtn, delBtn);
    card.appendChild(actions);
    fragment.appendChild(card);
  }
  els.contentList.replaceChildren(fragment);
}

function renderMemories() {
  const projectNames = new Map(
    state.bundle.memoryProjects.map((p) => [asString(p?.id), asString(p?.name, "Project")])
  );
  const items = state.bundle.memoryEntries.filter((entry) => {
    if (state.memoryProjectFilter !== "all" && entry?.projectId !== state.memoryProjectFilter) return false;
    return matchesQuery([entry?.title, entry?.text, entry?.type, projectNames.get(asString(entry?.projectId))]);
  });

  if (!items.length) {
    renderEmpty("No project memory notes match. Click + New Entry to add context notes.");
    return;
  }

  const fragment = document.createDocumentFragment();
  for (const entry of items) {
    const card = createEl("article", "card");
    card.appendChild(createEl("h3", "card-title", asString(entry?.title, "Memory Note")));
    const chipRow = createEl("div", "chip-row");
    const projectName = projectNames.get(asString(entry?.projectId));
    if (projectName) chipRow.appendChild(createEl("span", "chip", projectName));
    chipRow.appendChild(
      createEl("span", entry?.isPrivate !== false ? "chip chip-warning" : "chip chip-success", entry?.isPrivate !== false ? "Private" : "Attachable")
    );
    card.appendChild(chipRow);
    card.appendChild(createEl("pre", "prompt-body", asString(entry?.text)));

    const actions = createEl("div", "card-actions");
    const privBtn = createEl("button", "btn btn-secondary btn-sm", entry?.isPrivate !== false ? "Allow Attach" : "Mark Private");
    privBtn.type = "button";
    privBtn.addEventListener("click", () => {
      entry.isPrivate = !(entry.isPrivate !== false);
      entry.updatedAt = Date.now();
      persistBundle();
      render();
    });
    const editBtn = createEl("button", "btn btn-secondary btn-sm", "Edit");
    editBtn.type = "button";
    editBtn.addEventListener("click", () => openEditor("memories", entry));
    const delBtn = createEl("button", "btn btn-danger btn-sm", "Delete");
    delBtn.type = "button";
    delBtn.addEventListener("click", () => {
      if (!window.confirm(`Delete memory note "${asString(entry?.title, "this note")}"?`)) return;
      state.bundle.memoryEntries = state.bundle.memoryEntries.filter((x) => x !== entry);
      persistBundle();
      render();
    });
    actions.append(privBtn, editBtn, delBtn);
    card.appendChild(actions);
    fragment.appendChild(card);
  }
  els.contentList.replaceChildren(fragment);
}

function renderFrameworks() {
  const items = state.bundle.promptcraft_frameworks.filter((fw) =>
    matchesQuery([fw?.name, fw?.tagline, fw?.template])
  );
  if (!items.length) {
    renderEmpty("No custom frameworks in this bundle yet. Click + New Entry to build one.");
    return;
  }

  const fragment = document.createDocumentFragment();
  for (const fw of items) {
    const card = createEl("article", "card");
    const label = `${asString(fw?.emoji)} ${asString(fw?.name, "Framework")}`.trim();
    card.appendChild(createEl("h3", "card-title", label));
    if (fw?.tagline) card.appendChild(createEl("p", "hint", asString(fw.tagline)));
    card.appendChild(createEl("pre", "prompt-body", asString(fw?.template || fw?.systemPrompt)));

    const actions = createEl("div", "card-actions");
    const editBtn = createEl("button", "btn btn-secondary btn-sm", "Edit");
    editBtn.type = "button";
    editBtn.addEventListener("click", () => openEditor("frameworks", fw));
    const delBtn = createEl("button", "btn btn-danger btn-sm", "Delete");
    delBtn.type = "button";
    delBtn.addEventListener("click", () => {
      if (!window.confirm(`Delete custom framework "${asString(fw?.name, "this framework")}"?`)) return;
      state.bundle.promptcraft_frameworks = state.bundle.promptcraft_frameworks.filter((x) => x !== fw);
      persistBundle();
      render();
    });
    actions.append(editBtn, delBtn);
    card.appendChild(actions);
    fragment.appendChild(card);
  }
  els.contentList.replaceChildren(fragment);
}

function renderStyles() {
  const items = state.bundle.emailStyles.filter((s) =>
    matchesQuery([s?.name, s?.instructions])
  );
  if (!items.length) {
    renderEmpty("No email style presets found. Click + New Entry to create a style.");
    return;
  }

  const fragment = document.createDocumentFragment();
  for (const style of items) {
    const card = createEl("article", "card");
    card.appendChild(createEl("h3", "card-title", asString(style?.name, "Style Preset")));
    card.appendChild(createEl("pre", "prompt-body", asString(style?.instructions)));

    const actions = createEl("div", "card-actions");
    const editBtn = createEl("button", "btn btn-secondary btn-sm", "Edit");
    editBtn.type = "button";
    editBtn.addEventListener("click", () => openEditor("styles", style));
    const delBtn = createEl("button", "btn btn-danger btn-sm", "Delete");
    delBtn.type = "button";
    delBtn.addEventListener("click", () => {
      if (!window.confirm(`Delete email style "${asString(style?.name, "this preset")}"?`)) return;
      state.bundle.emailStyles = state.bundle.emailStyles.filter((x) => x !== style);
      persistBundle();
      render();
    });
    actions.append(editBtn, delBtn);
    card.appendChild(actions);
    fragment.appendChild(card);
  }
  els.contentList.replaceChildren(fragment);
}

function renderHistory() {
  const items = state.bundle.history.filter((h) =>
    matchesQuery([h?.original, h?.optimized, h?.frameworkName, h?.engineId])
  );
  if (!items.length) {
    renderEmpty("No redacted history entries in this bundle.");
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
    if (typeof h?.score === "number") chipRow.appendChild(createEl("span", "chip chip-success", `Score ${h.score}`));
    card.appendChild(chipRow);
    card.appendChild(createEl("pre", "prompt-body", optimized));

    const actions = createEl("div", "card-actions");
    const delBtn = createEl("button", "btn btn-danger btn-sm", "Remove");
    delBtn.type = "button";
    delBtn.addEventListener("click", () => {
      state.bundle.history = state.bundle.history.filter((x) => x !== h);
      persistBundle();
      render();
    });
    actions.appendChild(delBtn);
    card.appendChild(actions);
    fragment.appendChild(card);
  }
  els.contentList.replaceChildren(fragment);
}

function populateSandboxFrameworks() {
  const allFrameworks = [...BUILTIN_FRAMEWORKS, ...state.bundle.promptcraft_frameworks];
  const prev = els.sandboxFramework.value;
  els.sandboxFramework.replaceChildren();
  for (const fw of allFrameworks) {
    const opt = createEl("option", "", `${asString(fw.emoji)} ${asString(fw.name, "Framework")}`.trim());
    opt.value = asString(fw.id);
    els.sandboxFramework.appendChild(opt);
  }
  if (prev && allFrameworks.some((f) => f.id === prev)) {
    els.sandboxFramework.value = prev;
  }
}

function updateSandboxScore() {
  const result = scorePrompt(els.sandboxDraft.value);
  els.sandboxScoreBadge.textContent = els.sandboxDraft.value.trim() ? `Score ${result.score}/100` : "Score —";
  els.sandboxTraits.replaceChildren();
  for (const hit of result.hits) {
    els.sandboxTraits.appendChild(createEl("span", "chip chip-success", `✓ ${hit}`));
  }
  for (const miss of result.missed) {
    els.sandboxTraits.appendChild(createEl("span", "chip chip-warning", `+ Add ${miss}`));
  }
}

function render() {
  updateStats();
  const isSandbox = state.activeTab === "sandbox";
  els.sandboxPanel.classList.toggle("is-hidden", !isSandbox);
  els.contentList.classList.toggle("is-hidden", isSandbox);
  els.searchInput.classList.toggle("is-hidden", isSandbox);
  els.newItemBtn.classList.toggle("is-hidden", isSandbox || state.activeTab === "history");

  if (isSandbox) {
    closeEditor();
    els.subFilterBar.replaceChildren();
    populateSandboxFrameworks();
    updateSandboxScore();
    return;
  }

  renderSubFilters();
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
    state.bundle = normalizeBundle(JSON.parse(text));
    persistBundle();
    const total =
      state.bundle.promptcraft_library.length +
      state.bundle.memoryEntries.length +
      state.bundle.promptcraft_frameworks.length +
      state.bundle.emailStyles.length +
      state.bundle.history.length;
    setStatus(`Imported ${file.name} (${total} items, stored locally in browser).`);
    closeEditor();
    render();
  } catch (err) {
    setStatus(err instanceof Error ? err.message : "Invalid JSON backup file.", true);
  }
}

els.fileInput.addEventListener("change", () => {
  handleFile(els.fileInput.files?.[0]);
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
  handleFile(event.dataTransfer?.files?.[0]);
});

document.querySelectorAll(".tab").forEach((tab) => {
  tab.addEventListener("click", () => {
    state.activeTab = tab.dataset.tab || "library";
    closeEditor();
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

els.newItemBtn.addEventListener("click", () => {
  if (["library", "memories", "frameworks", "styles"].includes(state.activeTab)) {
    openEditor(state.activeTab, null);
  }
});

els.resetDraftBtn.addEventListener("click", () => {
  if (hasAnyItems() && !window.confirm("Clear all items in your local browser workspace? Export a backup first if you want to keep changes.")) {
    return;
  }
  state.bundle = emptyBundle();
  persistBundle();
  closeEditor();
  setStatus("Cleared local browser workspace.");
  render();
});

els.sandboxDraft.addEventListener("input", updateSandboxScore);

els.sandboxRunBtn.addEventListener("click", () => {
  const draft = els.sandboxDraft.value.trim();
  if (!draft) {
    setStatus("Enter a draft prompt in Quick Optimizer first.", true);
    return;
  }
  const allFrameworks = [...BUILTIN_FRAMEWORKS, ...state.bundle.promptcraft_frameworks];
  const fw = allFrameworks.find((f) => f.id === els.sandboxFramework.value) || BUILTIN_FRAMEWORKS[0];
  const tpl = asString(fw.template || fw.systemPrompt);
  const placeholderRe = /\{\{\s*(?:prompt|draft)\s*\}\}/gi;
  const output = placeholderRe.test(tpl)
    ? tpl.replace(placeholderRe, () => draft)
    : `${tpl}\n\nTask:\n${draft}`;
  els.sandboxOutput.value = output;
  const outScore = scorePrompt(output).score;
  setStatus(`Optimized offline with ${fw.name} (Quality score: ${outScore}/100).`);
});

els.sandboxCopyBtn.addEventListener("click", () => {
  const text = els.sandboxOutput.value.trim();
  if (!text) return;
  copyText(text, els.sandboxCopyBtn);
});

els.sandboxSaveBtn.addEventListener("click", () => {
  const text = els.sandboxOutput.value.trim() || els.sandboxDraft.value.trim();
  if (!text) return;
  const firstLine = els.sandboxDraft.value.trim().split("\n")[0].slice(0, 64) || "Optimized Prompt";
  const now = Date.now();
  state.bundle.promptcraft_library.unshift({
    id: makeId("lib"),
    title: firstLine,
    text,
    original: els.sandboxDraft.value.trim(),
    labels: ["Optimized"],
    framework: els.sandboxFramework.value,
    engine: "companion-offline",
    createdAt: now,
    updatedAt: now
  });
  persistBundle();
  setStatus(`Saved "${firstLine}" to Library.`);
  updateStats();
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
  setStatus("Exported BackupBundleV2 JSON — ready to import on Android.");
});

// Theme persistence
const savedTheme = localStorage.getItem(THEME_KEY);
if (savedTheme === "dark" || savedTheme === "light") {
  document.documentElement.dataset.theme = savedTheme;
}
els.themeToggleBtn.addEventListener("click", () => {
  const isDark = document.documentElement.dataset.theme === "dark" ||
    (!document.documentElement.dataset.theme && window.matchMedia("(prefers-color-scheme: dark)").matches);
  const next = isDark ? "light" : "dark";
  document.documentElement.dataset.theme = next;
  localStorage.setItem(THEME_KEY, next);
});

render();
