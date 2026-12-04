/**
 * ==============================================================================
 * AI Answerer Platform - Unified Frontend Controller (v2.0 Production)
 * Manages Guided Question Bank Synthesis, Dynamic ETA, Reference Document Ingestion,
 * Mermaid Concept Diagrams, and Dedicated Black-and-White Document Export.
 * ==============================================================================
 */

// Global Application State
const state = {
  operator: localStorage.getItem('rag_operator_name') || 'Student Researcher',
  apiKey: localStorage.getItem('rag_api_key') || '',
  activeMode: 'qb', // 'qb' or 'chat'
  
  // Question Bank
  selectedQbFile: null,
  qbQuestions: [],
  qbFilename: '',
  isParsingQb: false,

  // Reference Documentation
  selectedRefFile: null,
  refDocuments: [],
  isUploadingRef: false,

  // Synthesis & ETA
  isSynthesizing: false,
  estimatedEtaSeconds: 0,
  synthesisResults: [],
  markdownExport: '',
  htmlExport: '',

  // Chat Mode
  isChatQuerying: false,
};

// DOM Elements Cache
const elements = {
  // Navigation & Session
  tabModeQb: document.getElementById('tabModeQb'),
  tabModeChat: document.getElementById('tabModeChat'),
  qbWorkflowView: document.getElementById('qbWorkflowView'),
  chatWorkflowView: document.getElementById('chatWorkflowView'),
  operatorBtn: document.getElementById('operatorBtn'),
  operatorLabel: document.getElementById('operatorLabel'),
  resetWorkflowBtn: document.getElementById('resetWorkflowBtn'),

  // Telemetry & Health
  healthBadge: document.getElementById('healthBadge'),
  healthBeacon: document.getElementById('healthBeacon'),
  healthText: document.getElementById('healthText'),
  telemetryHeap: document.getElementById('telemetryHeap'),
  telemetryChunks: document.getElementById('telemetryChunks'),
  openApiKeyBtn: document.getElementById('openApiKeyBtn'),

  // Stepper Badges
  stepBadge1: document.getElementById('stepBadge1'),
  stepBadge2: document.getElementById('stepBadge2'),
  stepBadge3: document.getElementById('stepBadge3'),
  stepBadge4: document.getElementById('stepBadge4'),

  // Step 1: QB Ingestion
  step1Card: document.getElementById('step1Card'),
  qbCountBadge: document.getElementById('qbCountBadge'),
  qbDropzone: document.getElementById('qbDropzone'),
  qbFileInput: document.getElementById('qbFileInput'),
  qbSelectedFileName: document.getElementById('qbSelectedFileName'),
  qbTextInput: document.getElementById('qbTextInput'),
  parseQbBtn: document.getElementById('parseQbBtn'),
  parseQbIcon: document.getElementById('parseQbIcon'),
  parseQbText: document.getElementById('parseQbText'),
  parsedQuestionsContainer: document.getElementById('parsedQuestionsContainer'),
  parsedQuestionsList: document.getElementById('parsedQuestionsList'),
  clearQbBtn: document.getElementById('clearQbBtn'),

  // Step 2: Reference Docs
  step2Card: document.getElementById('step2Card'),
  refDocCountBadge: document.getElementById('refDocCountBadge'),
  refDropzone: document.getElementById('refDropzone'),
  refFileInput: document.getElementById('refFileInput'),
  refSelectedFileName: document.getElementById('refSelectedFileName'),
  uploadRefBtn: document.getElementById('uploadRefBtn'),
  uploadRefIcon: document.getElementById('uploadRefIcon'),
  uploadRefText: document.getElementById('uploadRefText'),
  refUploadProgress: document.getElementById('refUploadProgress'),
  refUploadProgressBar: document.getElementById('refUploadProgressBar'),
  totalRefChunksText: document.getElementById('totalRefChunksText'),
  refDocsTableBody: document.getElementById('refDocsTableBody'),

  // Step 3: Synthesis & ETA
  step3Card: document.getElementById('step3Card'),
  etaEstimateText: document.getElementById('etaEstimateText'),
  startSynthesisBtn: document.getElementById('startSynthesisBtn'),
  synthesisBtnIcon: document.getElementById('synthesisBtnIcon'),
  synthesisBtnText: document.getElementById('synthesisBtnText'),
  synthesisProgressContainer: document.getElementById('synthesisProgressContainer'),
  synthesisStatusText: document.getElementById('synthesisStatusText'),
  liveCountdownText: document.getElementById('liveCountdownText'),
  synthesisProgressBar: document.getElementById('synthesisProgressBar'),

  // Step 4: Answer Document & Downloads
  step4Card: document.getElementById('step4Card'),
  downloadDocxBtn: document.getElementById('downloadDocxBtn'),
  directPrintBtn: document.getElementById('directPrintBtn'),
  downloadMdBtn: document.getElementById('downloadMdBtn'),
  downloadDocBtn: document.getElementById('downloadDocBtn'),
  previewTabPrint: document.getElementById('previewTabPrint'),
  previewTabWord: document.getElementById('previewTabWord'),
  previewTabMd: document.getElementById('previewTabMd'),
  bwDocumentPreview: document.getElementById('bwDocumentPreview'),
  wordDocumentPreview: document.getElementById('wordDocumentPreview'),
  mdDocumentPreview: document.getElementById('mdDocumentPreview'),

  // Chat Mode Controls
  chatDocFilterSelect: document.getElementById('chatDocFilterSelect'),
  chatTopKInput: document.getElementById('chatTopKInput'),
  chatTopKVal: document.getElementById('chatTopKVal'),
  chatClearBtn: document.getElementById('chatClearBtn'),
  chatMessages: document.getElementById('chatMessages'),
  chatWelcomeMessage: document.getElementById('chatWelcomeMessage'),
  chatForm: document.getElementById('chatForm'),
  chatInput: document.getElementById('chatInput'),
  chatSendBtn: document.getElementById('chatSendBtn'),

  // Modals
  operatorModal: document.getElementById('operatorModal'),
  operatorInput: document.getElementById('operatorInput'),
  closeOperatorBtn: document.getElementById('closeOperatorBtn'),
  saveOperatorBtn: document.getElementById('saveOperatorBtn'),
  apiKeyModal: document.getElementById('apiKeyModal'),
  apiKeyInput: document.getElementById('apiKeyInput'),
  closeApiKeyBtn: document.getElementById('closeApiKeyBtn'),
  saveApiKeyBtn: document.getElementById('saveApiKeyBtn'),

  // Toasts
  toastContainer: document.getElementById('toastContainer'),
};

// -------------------------------------------------------------
// Helper: Request Headers
// -------------------------------------------------------------
function getHeaders(extraHeaders = {}) {
  const headers = { ...extraHeaders };
  if (state.apiKey && state.apiKey.trim()) {
    headers['X-API-Key'] = state.apiKey.trim();
  }
  return headers;
}

// -------------------------------------------------------------
// Toast Notifications
// -------------------------------------------------------------
function showToast(message, type = 'info') {
  const toast = document.createElement('div');
  const isError = type === 'error';
  const isSuccess = type === 'success';

  toast.className = `px-4 py-2.5 rounded-xl text-xs font-medium shadow-2xl flex items-center gap-2 transition-all transform translate-y-2 opacity-0 pointer-events-auto border ${
    isError
      ? 'bg-red-950/90 text-red-200 border-red-800'
      : isSuccess
      ? 'bg-emerald-950/90 text-emerald-200 border-emerald-800'
      : 'bg-slate-900/90 text-slate-200 border-slate-700'
  }`;

  const iconName = isError ? 'error' : isSuccess ? 'check_circle' : 'info';
  toast.innerHTML = `
    <span class="material-symbols-rounded text-base">${iconName}</span>
    <span>${message}</span>
  `;

  elements.toastContainer.appendChild(toast);

  setTimeout(() => toast.classList.remove('translate-y-2', 'opacity-0'), 10);
  setTimeout(() => {
    toast.classList.add('translate-y-2', 'opacity-0');
    setTimeout(() => toast.remove(), 300);
  }, 3500);
}

// -------------------------------------------------------------
// 1. Health Probe & Prometheus Metrics
// -------------------------------------------------------------
async function checkHealth() {
  try {
    const res = await fetch('/health', { headers: getHeaders() });
    if (res.status === 200) {
      elements.healthBeacon.className = 'w-2.5 h-2.5 rounded-full bg-emerald-500 beacon-pulse-green';
      elements.healthText.textContent = 'System Healthy';
      elements.healthText.className = 'font-medium text-emerald-400';
    } else if (res.status === 503) {
      elements.healthBeacon.className = 'w-2.5 h-2.5 rounded-full bg-amber-500 beacon-pulse-amber';
      elements.healthText.textContent = 'Degraded (Gateway)';
      elements.healthText.className = 'font-medium text-amber-400';
    } else {
      elements.healthBeacon.className = 'w-2.5 h-2.5 rounded-full bg-red-500 beacon-pulse-red';
      elements.healthText.textContent = `Status ${res.status}`;
      elements.healthText.className = 'font-medium text-red-400';
    }
  } catch (err) {
    elements.healthBeacon.className = 'w-2.5 h-2.5 rounded-full bg-red-500';
    elements.healthText.textContent = 'Backend Offline';
    elements.healthText.className = 'font-medium text-red-400';
  }
}

async function fetchMetrics() {
  try {
    const res = await fetch('/metrics', { headers: getHeaders() });
    if (res.status !== 200) return;
    const text = await res.text();

    const heapMatch = text.match(/jvm_memory_used_bytes\s+([0-9.]+)/);
    if (heapMatch) {
      const mb = Math.round(parseFloat(heapMatch[1]) / (1024 * 1024));
      elements.telemetryHeap.textContent = `${mb} MB Heap`;
    }

    const chunksMatch = text.match(/rag_chunks_total\s+([0-9]+)/);
    if (chunksMatch) {
      elements.telemetryChunks.textContent = `${chunksMatch[1]} Chunks`;
      elements.totalRefChunksText.textContent = `${chunksMatch[1]} chunks indexed`;
    }
  } catch (err) {
    // Ignore metrics polling errors
  }
}

// -------------------------------------------------------------
// 2. Fetch Reference Documents
// -------------------------------------------------------------
async function fetchDocuments() {
  try {
    const res = await fetch('/documents', { headers: getHeaders() });
    if (res.status !== 200) return;
    const data = await res.json();
    state.refDocuments = data.documents || [];

    renderRefDocumentsTable();
    updateChatDocFilter();
    updateEtaEstimate();
  } catch (err) {
    console.error('Failed to fetch documents:', err);
  }
}

function renderRefDocumentsTable() {
  const tbody = elements.refDocsTableBody;
  elements.refDocCountBadge.textContent = `${state.refDocuments.length} Files`;

  if (state.refDocuments.length === 0) {
    tbody.innerHTML = `
      <tr>
        <td colspan="3" class="py-4 text-center text-slate-500 font-sans text-xs">
          No reference documents loaded yet. Upload reference materials above!
        </td>
      </tr>
    `;
    return;
  }

  tbody.innerHTML = state.refDocuments.map(doc => {
    const sizeKb = (doc.file_size_bytes / 1024).toFixed(1);
    return `
      <tr class="hover:bg-slate-900/60 transition-colors">
        <td class="py-2 pr-2 text-slate-200 truncate max-w-[140px]" title="${escapeHtml(doc.filename)}">
          ${escapeHtml(doc.filename)}
        </td>
        <td class="py-2 text-right text-emerald-400">${doc.chunk_count}</td>
        <td class="py-2 text-right">
          <button onclick="deleteRefDocument('${doc.doc_id}', '${escapeHtml(doc.filename)}')" class="text-slate-400 hover:text-red-400 p-0.5 rounded transition-colors" title="Delete document">
            <span class="material-symbols-rounded text-sm">delete</span>
          </button>
        </td>
      </tr>
    `;
  }).join('');
}

window.deleteRefDocument = async function(docId, filename) {
  if (!confirm(`Delete "${filename}" and its vector embeddings?`)) return;

  try {
    const res = await fetch(`/documents/${docId}`, {
      method: 'DELETE',
      headers: getHeaders(),
    });
    if (res.status === 200) {
      showToast(`Deleted "${filename}"`, 'success');
      await fetchDocuments();
      await fetchMetrics();
    } else {
      showToast(`Failed to delete document: ${res.statusText}`, 'error');
    }
  } catch (err) {
    showToast(`Error deleting document: ${err.message}`, 'error');
  }
};

// -------------------------------------------------------------
// 3. STEP 1: Question Bank (QB) Ingestion Handlers
// -------------------------------------------------------------
function setupQbHandlers() {
  // Dropzone clicks
  elements.qbDropzone.addEventListener('click', () => elements.qbFileInput.click());

  // Drag and drop for QB
  ['dragenter', 'dragover'].forEach(name => {
    elements.qbDropzone.addEventListener(name, (e) => {
      e.preventDefault();
      elements.qbDropzone.classList.add('dropzone-dragover');
    });
  });

  ['dragleave', 'drop'].forEach(name => {
    elements.qbDropzone.addEventListener(name, (e) => {
      e.preventDefault();
      elements.qbDropzone.classList.remove('dropzone-dragover');
    });
  });

  elements.qbDropzone.addEventListener('drop', (e) => {
    if (e.dataTransfer.files.length > 0) {
      handleQbFileSelected(e.dataTransfer.files[0]);
    }
  });

  elements.qbFileInput.addEventListener('change', (e) => {
    if (e.target.files.length > 0) {
      handleQbFileSelected(e.target.files[0]);
    }
  });

  elements.parseQbBtn.addEventListener('click', handleParseQb);
  elements.clearQbBtn.addEventListener('click', clearQuestionBank);
}

function handleQbFileSelected(file) {
  const allowed = ['.txt', '.pdf', '.docx', '.doc'];
  const ext = file.name.substring(file.name.lastIndexOf('.')).toLowerCase();
  if (!allowed.includes(ext)) {
    showToast(`Unsupported QB file type: ${file.name}. Allowed: .txt, .pdf, .doc, .docx`, 'error');
    return;
  }
  state.selectedQbFile = file;
  elements.qbSelectedFileName.textContent = `${file.name} (${(file.size / 1024).toFixed(1)} KB)`;
}

async function handleParseQb() {
  if (state.isParsingQb) return;

  const rawText = elements.qbTextInput.value.trim();
  if (!state.selectedQbFile && !rawText) {
    showToast('Please select a Question Bank file or paste question text.', 'error');
    return;
  }

  state.isParsingQb = true;
  elements.parseQbBtn.disabled = true;
  elements.parseQbIcon.textContent = 'sync';
  elements.parseQbIcon.classList.add('animate-spin');
  elements.parseQbText.textContent = 'Extracting Questions...';

  try {
    let res;
    if (state.selectedQbFile) {
      const formData = new FormData();
      formData.append('file', state.selectedQbFile);
      res = await fetch('/qb/parse', {
        method: 'POST',
        headers: getHeaders(),
        body: formData,
      });
    } else {
      res = await fetch('/qb/parse', {
        method: 'POST',
        headers: getHeaders({ 'Content-Type': 'application/json' }),
        body: JSON.stringify({ text: rawText, filename: 'pasted_questions.txt' }),
      });
    }

    if (res.status === 200) {
      const data = await res.json();
      state.qbQuestions = data.questions || [];
      state.qbFilename = data.filename || 'Question Bank';
      
      if (state.qbQuestions.length === 0) {
        showToast('No distinct questions found. Please check document formatting.', 'error');
      } else {
        showToast(`Loaded ${state.qbQuestions.length} questions from ${state.qbFilename}`, 'success');
        renderParsedQuestions();
        advanceToStep2();
      }
    } else {
      const err = await res.json().catch(() => ({ detail: res.statusText }));
      showToast(err.detail || err.title || `Parse error (${res.status})`, 'error');
    }
  } catch (err) {
    showToast(`Network error parsing Question Bank: ${err.message}`, 'error');
  } finally {
    state.isParsingQb = false;
    elements.parseQbBtn.disabled = false;
    elements.parseQbIcon.textContent = 'task_alt';
    elements.parseQbIcon.classList.remove('animate-spin');
    elements.parseQbText.textContent = 'Parse & Load Question Bank';
  }
}

function renderParsedQuestions() {
  elements.qbCountBadge.textContent = `${state.qbQuestions.length} Questions`;
  elements.parsedQuestionsContainer.classList.remove('hidden');

  elements.parsedQuestionsList.innerHTML = state.qbQuestions.map(q => `
    <div class="p-2 rounded-lg bg-slate-900 border border-slate-800 flex items-start gap-2">
      <span class="px-1.5 py-0.5 rounded bg-blue-500/20 text-blue-400 font-bold shrink-0">Q${q.index}</span>
      <div class="flex-1 min-w-0">
        <p class="text-slate-200 text-xs font-sans truncate">${escapeHtml(q.text)}</p>
        <span class="text-[10px] text-slate-400">${escapeHtml(q.category || 'General')}</span>
      </div>
    </div>
  `).join('');

  updateEtaEstimate();
}

function clearQuestionBank() {
  state.qbQuestions = [];
  state.selectedQbFile = null;
  elements.qbSelectedFileName.textContent = 'Supports .TXT, .PDF, .DOC, .DOCX';
  elements.qbFileInput.value = '';
  elements.qbTextInput.value = '';
  elements.qbCountBadge.textContent = '0 Questions';
  elements.parsedQuestionsContainer.classList.add('hidden');
  elements.parsedQuestionsList.innerHTML = '';
  showToast('Question Bank cleared.', 'info');
  updateEtaEstimate();
}

function advanceToStep2() {
  // Update Stepper Badges
  elements.stepBadge1.className = 'step-pill step-complete';
  elements.stepBadge2.className = 'step-pill step-active';

  // Unlock Step 2
  elements.step2Card.classList.remove('opacity-60', 'pointer-events-none');
  elements.step2Card.classList.add('border-l-emerald-500');
  elements.step2Card.scrollIntoView({ behavior: 'smooth', block: 'nearest' });

  // If reference documents already exist, unlock Step 3
  if (state.refDocuments.length > 0) {
    advanceToStep3();
  }
}

// -------------------------------------------------------------
// 4. STEP 2: Reference Documentation Ingestion Handlers
// -------------------------------------------------------------
function setupRefHandlers() {
  elements.refDropzone.addEventListener('click', () => elements.refFileInput.click());

  ['dragenter', 'dragover'].forEach(name => {
    elements.refDropzone.addEventListener(name, (e) => {
      e.preventDefault();
      elements.refDropzone.classList.add('dropzone-dragover');
    });
  });

  ['dragleave', 'drop'].forEach(name => {
    elements.refDropzone.addEventListener(name, (e) => {
      e.preventDefault();
      elements.refDropzone.classList.remove('dropzone-dragover');
    });
  });

  elements.refDropzone.addEventListener('drop', (e) => {
    if (e.dataTransfer.files.length > 0) {
      handleRefFileSelected(e.dataTransfer.files[0]);
    }
  });

  elements.refFileInput.addEventListener('change', (e) => {
    if (e.target.files.length > 0) {
      handleRefFileSelected(e.target.files[0]);
    }
  });

  elements.uploadRefBtn.addEventListener('click', handleUploadRef);
}

function handleRefFileSelected(file) {
  const allowed = ['.pdf', '.doc', '.docx', '.pptx', '.txt'];
  const ext = file.name.substring(file.name.lastIndexOf('.')).toLowerCase();
  if (!allowed.includes(ext)) {
    showToast(`Unsupported file: ${file.name}. Allowed: PDF, DOC, DOCX, PPTX, TXT`, 'error');
    return;
  }
  if (file.size > 50 * 1024 * 1024) {
    showToast(`File exceeds 50MB limit: ${(file.size / (1024 * 1024)).toFixed(1)}MB`, 'error');
    return;
  }

  state.selectedRefFile = file;
  elements.refSelectedFileName.textContent = `${file.name} (${(file.size / 1024).toFixed(1)} KB)`;
  elements.uploadRefBtn.disabled = false;
  elements.uploadRefBtn.classList.remove('opacity-40');
}

async function handleUploadRef() {
  if (!state.selectedRefFile || state.isUploadingRef) return;

  state.isUploadingRef = true;
  elements.uploadRefBtn.disabled = true;
  elements.uploadRefIcon.textContent = 'sync';
  elements.uploadRefIcon.classList.add('animate-spin');
  elements.uploadRefText.textContent = 'Chunking & Embedding...';
  elements.refUploadProgress.classList.remove('hidden');

  let pct = 20;
  elements.refUploadProgressBar.style.width = pct + '%';
  const progressTimer = setInterval(() => {
    if (pct < 85) {
      pct += 15;
      elements.refUploadProgressBar.style.width = pct + '%';
    }
  }, 150);

  try {
    const formData = new FormData();
    formData.append('file', state.selectedRefFile);
    formData.append('chunk_size', '512');
    formData.append('chunk_overlap', '64');

    const res = await fetch('/upload', {
      method: 'POST',
      headers: getHeaders(),
      body: formData,
    });

    clearInterval(progressTimer);
    elements.refUploadProgressBar.style.width = '100%';

    if (res.status === 200) {
      const data = await res.json();
      showToast(`Indexed "${data.filename}" (${data.chunk_count} chunks)`, 'success');
      state.selectedRefFile = null;
      elements.refSelectedFileName.textContent = 'PDF, DOC, DOCX, PPTX, TXT (up to 50MB)';
      elements.refFileInput.value = '';

      await fetchDocuments();
      await fetchMetrics();

      if (state.qbQuestions.length > 0) {
        advanceToStep3();
      }
    } else {
      const err = await res.json().catch(() => ({ detail: res.statusText }));
      showToast(err.detail || err.title || `Upload error ${res.status}`, 'error');
    }
  } catch (err) {
    clearInterval(progressTimer);
    showToast(`Network error uploading reference: ${err.message}`, 'error');
  } finally {
    setTimeout(() => {
      elements.refUploadProgress.classList.add('hidden');
      elements.refUploadProgressBar.style.width = '0%';
    }, 400);

    state.isUploadingRef = false;
    elements.uploadRefBtn.disabled = true;
    elements.uploadRefBtn.classList.add('opacity-40');
    elements.uploadRefIcon.textContent = 'add_circle';
    elements.uploadRefIcon.classList.remove('animate-spin');
    elements.uploadRefText.textContent = 'Index Reference Document';
  }
}

function advanceToStep3() {
  elements.stepBadge2.className = 'step-pill step-complete';
  elements.stepBadge3.className = 'step-pill step-active';

  elements.step3Card.classList.remove('opacity-60', 'pointer-events-none');
  elements.step3Card.classList.add('border-l-violet-500');
  updateEtaEstimate();
}

// -------------------------------------------------------------
// 5. STEP 3: ETA Calculation & Synthesis Handlers
// -------------------------------------------------------------
function updateEtaEstimate() {
  const qCount = state.qbQuestions.length;
  let chunkCount = 0;
  state.refDocuments.forEach(d => chunkCount += (d.chunk_count || 0));

  if (qCount === 0) {
    elements.etaEstimateText.textContent = 'Estimated ETA: -- seconds';
    state.estimatedEtaSeconds = 0;
    return;
  }

  // Formula: (qCount * 2.2s) + (chunkCount * 0.04s) + 1.0s
  const etaSec = Math.round(((qCount * 2.2) + (chunkCount * 0.04) + 1.0) * 10) / 10;
  state.estimatedEtaSeconds = etaSec;
  elements.etaEstimateText.textContent = `Estimated ETA: ~${etaSec}s (${qCount} Qs &bull; ${chunkCount} chunks)`;
}

function setupSynthesisHandlers() {
  elements.startSynthesisBtn.addEventListener('click', handleStartSynthesis);
  if (elements.downloadDocxBtn) elements.downloadDocxBtn.addEventListener('click', handleDownloadDocx);
  if (elements.directPrintBtn) elements.directPrintBtn.addEventListener('click', handleDirectPrint);
  if (elements.downloadMdBtn) elements.downloadMdBtn.addEventListener('click', () => downloadFile('synthesis_report.md', state.markdownExport, 'text/markdown'));
  if (elements.downloadDocBtn) elements.downloadDocBtn.addEventListener('click', handleDownloadWord);
  setupPreviewTabs();
}

async function handleStartSynthesis() {
  if (state.isSynthesizing || state.qbQuestions.length === 0) return;

  state.isSynthesizing = true;
  elements.startSynthesisBtn.disabled = true;
  elements.synthesisBtnIcon.textContent = 'hourglass_empty';
  elements.synthesisBtnIcon.classList.add('animate-spin');
  elements.synthesisBtnText.textContent = 'Synthesizing Knowledge & Diagrams...';

  elements.synthesisProgressContainer.classList.remove('hidden');
  elements.synthesisProgressBar.style.width = '5%';

  const totalEta = Math.max(5, state.estimatedEtaSeconds);
  let elapsed = 0;
  elements.liveCountdownText.textContent = `Elapsed: 0s | ETA: ~${Math.round(totalEta)}s`;

  const timerInterval = setInterval(() => {
    elapsed++;
    const remaining = Math.max(0, Math.round(totalEta - elapsed));
    elements.liveCountdownText.textContent = `Elapsed: ${elapsed}s | ETA: ~${remaining}s`;

    const progressPct = Math.min(92, Math.round((elapsed / totalEta) * 100));
    elements.synthesisProgressBar.style.width = progressPct + '%';
  }, 1000);

  elements.synthesisStatusText.textContent = `Resolving ${state.qbQuestions.length} questions against reference docs...`;

  try {
    const payload = {
      questions: state.qbQuestions,
      operator: state.operator,
      title: `${state.qbFilename || 'Question Bank'} Knowledge Synthesis Report`,
      top_k: 5,
    };

    const res = await fetch('/qb/generate', {
      method: 'POST',
      headers: getHeaders({ 'Content-Type': 'application/json' }),
      body: JSON.stringify(payload),
    });

    clearInterval(timerInterval);
    elements.synthesisProgressBar.style.width = '100%';

    if (res.status === 200) {
      const data = await res.json();
      state.synthesisResults = data.results || [];
      state.markdownExport = data.markdown_export || '';
      state.htmlExport = data.html_export || '';

      showToast(`Successfully synthesized answers for all ${state.synthesisResults.length} questions!`, 'success');
      elements.synthesisStatusText.textContent = 'Synthesis Complete!';

      advanceToStep4();
      renderAllDocumentPreviews(data);
    } else {
      const err = await res.json().catch(() => ({ detail: res.statusText }));
      showToast(err.detail || err.title || `Synthesis error (${res.status})`, 'error');
      elements.synthesisStatusText.textContent = 'Synthesis failed. Please review error toast.';
    }
  } catch (err) {
    clearInterval(timerInterval);
    showToast(`Network error during knowledge synthesis: ${err.message}`, 'error');
    elements.synthesisStatusText.textContent = 'Synthesis interrupted.';
  } finally {
    state.isSynthesizing = false;
    elements.startSynthesisBtn.disabled = false;
    elements.synthesisBtnIcon.textContent = 'auto_awesome';
    elements.synthesisBtnIcon.classList.remove('animate-spin');
    elements.synthesisBtnText.textContent = 'Re-Run Generation & Knowledge Synthesis';
  }
}

function advanceToStep4() {
  elements.stepBadge3.className = 'step-pill step-complete';
  elements.stepBadge4.className = 'step-pill step-active';

  elements.step4Card.classList.remove('opacity-60', 'pointer-events-none');
  elements.step4Card.classList.add('border-l-white');
  elements.step4Card.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
}

// -------------------------------------------------------------
// 6. STEP 4: Render Minimalist Black & White Document Preview
// -------------------------------------------------------------
function renderAllDocumentPreviews(data) {
  renderMonochromeDocumentPreview(data);
  renderWordDocumentPreview(data);
  renderMarkdownPreview(data);
}

function setupPreviewTabs() {
  const tabConfig = [
    { btn: elements.previewTabPrint, panel: elements.bwDocumentPreview },
    { btn: elements.previewTabWord, panel: elements.wordDocumentPreview },
    { btn: elements.previewTabMd, panel: elements.mdDocumentPreview },
  ];

  tabConfig.forEach(({ btn, panel }) => {
    if (!btn) return;
    btn.addEventListener('click', () => {
      tabConfig.forEach(t => {
        if (t.btn) {
          t.btn.classList.remove('active', 'bg-slate-800', 'text-white');
          t.btn.classList.add('text-slate-400');
        }
        if (t.panel) t.panel.classList.add('hidden');
      });
      btn.classList.add('active', 'bg-slate-800', 'text-white');
      btn.classList.remove('text-slate-400');
      if (panel) panel.classList.remove('hidden');
    });
  });
}

function renderMonochromeDocumentPreview(data) {
  const container = elements.bwDocumentPreview;
  if (!container) return;
  const results = data.results || [];
  const refDocs = data.reference_documents || [];
  const nowStr = new Date().toLocaleString();

  let html = `
    <div class="bw-header-title">${escapeHtml(data.title || 'Question Bank Synthesis Report')}</div>
    <table class="bw-meta-box">
      <tr><td class="label">Generated Timestamp</td><td>${escapeHtml(nowStr)}</td></tr>
      <tr><td class="label">Session Operator</td><td>${escapeHtml(data.operator || state.operator)}</td></tr>
      <tr><td class="label">Questions Resolved</td><td>${results.length} Questions</td></tr>
      <tr><td class="label">Reference Docs</td><td>${escapeHtml(refDocs.length > 0 ? refDocs.join(', ') : 'All Active Ledger Documents')}</td></tr>
    </table>
  `;

  results.forEach(r => {
    let diagramHtml = '';
    if (r.diagram_syntax && r.diagram_syntax.trim()) {
      diagramHtml = `
        <div class="bw-section-label">Concept &amp; Workflow Diagram</div>
        <div class="bw-diagram-box">
          <pre class="mermaid">${escapeHtml(r.diagram_syntax)}</pre>
        </div>
      `;
    }

    html += `
      <div class="bw-question-card">
        <div class="bw-question-header">QUESTION ${r.index}: ${escapeHtml(r.question)}</div>
        <div class="bw-section-label">Grounded Synthesis Answer</div>
        <div class="bw-answer-text">${escapeHtml(r.answer)}</div>
        ${diagramHtml}
      </div>
    `;
  });

  container.innerHTML = html;

  // Initialize and run Mermaid.js to render diagrams in pure monochrome
  try {
    if (window.mermaid) {
      window.mermaid.initialize({
        startOnLoad: false,
        theme: 'neutral',
        themeVariables: {
          primaryColor: '#ffffff',
          primaryTextColor: '#000000',
          primaryBorderColor: '#000000',
          lineColor: '#000000',
          secondaryColor: '#ffffff',
          tertiaryColor: '#ffffff'
        }
      });
      window.mermaid.run({
        querySelector: '.mermaid'
      });
    }
  } catch (err) {
    console.error('Mermaid render error:', err);
  }
}

function renderWordDocumentPreview(data) {
  const container = elements.wordDocumentPreview;
  if (!container) return;
  const results = data.results || [];
  const refDocs = data.reference_documents || [];
  const nowStr = new Date().toLocaleString();

  let content = `
    <div class="word-page">
      <h1>${escapeHtml(data.title || 'Question Bank Synthesis Report')}</h1>
      <p style="text-align:center; font-size: 0.85rem; margin-bottom: 0.75rem;">
        <em>Generated: ${escapeHtml(nowStr)} | Operator: ${escapeHtml(data.operator || state.operator)}</em>
      </p>
      ${refDocs.length > 0 ? `<p style="font-size:0.85rem; margin-bottom:1rem;"><strong>Reference Materials:</strong> ${escapeHtml(refDocs.join(', '))}</p>` : ''}
      <hr style="border: 1px solid #000000; margin-bottom: 1.25rem;"/>
  `;

  results.forEach(r => {
    content += `
      <h2>Question ${r.index}: ${escapeHtml(r.question)}</h2>
      <h3>Grounded Synthesis Answer</h3>
      <p>${escapeHtml(r.answer)}</p>
    `;
    if (r.diagram_syntax && r.diagram_syntax.trim()) {
      content += `
        <h3>Concept &amp; Workflow Diagram</h3>
        <pre class="word-diagram-pre">${escapeHtml(r.diagram_syntax)}</pre>
      `;
    }
  });

  content += `</div>`;
  container.innerHTML = content;
}

function renderMarkdownPreview(data) {
  const container = elements.mdDocumentPreview;
  if (!container) return;
  const md = data.markdown_export || state.markdownExport || '';
  container.innerHTML = `
    <div class="flex justify-between items-center pb-2 mb-3 border-b border-slate-700">
      <span class="text-xs text-slate-400 font-mono">Raw Markdown Stream</span>
      <button id="copyMdBtn" class="px-2.5 py-1 bg-slate-800 hover:bg-slate-700 text-slate-200 rounded text-[11px] font-sans flex items-center gap-1 border border-slate-700 cursor-pointer">
        <span class="material-symbols-rounded text-sm">content_copy</span> Copy Markdown
      </button>
    </div>
    <pre class="font-mono text-slate-300 leading-relaxed text-xs">${escapeHtml(md)}</pre>
  `;

  const copyBtn = document.getElementById('copyMdBtn');
  if (copyBtn) {
    copyBtn.addEventListener('click', () => {
      navigator.clipboard.writeText(state.markdownExport || md).then(() => {
        showToast('Markdown copied to clipboard!', 'success');
      });
    });
  }
}

// -------------------------------------------------------------
// Dedicated File Download Helpers
// -------------------------------------------------------------
function downloadFile(filename, content, mimeType) {
  if (!content) {
    showToast('Document content not ready. Run synthesis first.', 'error');
    return;
  }
  const blob = new Blob([content], { type: mimeType });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);
  URL.revokeObjectURL(url);
  showToast(`Downloaded ${filename}`, 'success');
}

async function handleDownloadDocx() {
  if (state.synthesisResults.length === 0) {
    showToast('Run synthesis first before downloading Word DOCX.', 'error');
    return;
  }

  try {
    const payload = {
      format: 'docx',
      title: `${state.qbFilename || 'Question Bank'} Knowledge Synthesis Report`,
      operator: state.operator,
      results: state.synthesisResults,
      reference_documents: state.refDocuments.map(d => d.filename),
    };

    const res = await fetch('/qb/export', {
      method: 'POST',
      headers: getHeaders({ 'Content-Type': 'application/json' }),
      body: JSON.stringify(payload),
    });

    if (res.status === 200) {
      const blob = await res.blob();
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = 'synthesis_report.docx';
      document.body.appendChild(a);
      a.click();
      document.body.removeChild(a);
      URL.revokeObjectURL(url);
      showToast('Downloaded Word document (synthesis_report.docx)', 'success');
    } else {
      showToast('Failed to export DOCX document', 'error');
    }
  } catch (err) {
    showToast(`Error downloading DOCX: ${err.message}`, 'error');
  }
}

function handleDirectPrint() {
  if (state.synthesisResults.length === 0) {
    showToast('Run synthesis first before printing.', 'error');
    return;
  }
  // Ensure the print/pdf tab is active before triggering window.print()
  if (elements.previewTabPrint) {
    elements.previewTabPrint.click();
  }
  setTimeout(() => {
    window.print();
  }, 120);
}

async function handleDownloadWord() {
  if (state.synthesisResults.length === 0) {
    showToast('Run synthesis first before downloading Word document.', 'error');
    return;
  }

  try {
    const payload = {
      format: 'doc',
      title: `${state.qbFilename || 'Question Bank'} Knowledge Synthesis Report`,
      operator: state.operator,
      results: state.synthesisResults,
      reference_documents: state.refDocuments.map(d => d.filename),
    };

    const res = await fetch('/qb/export', {
      method: 'POST',
      headers: getHeaders({ 'Content-Type': 'application/json' }),
      body: JSON.stringify(payload),
    });

    if (res.status === 200) {
      const blob = await res.blob();
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = 'synthesis_report.doc';
      document.body.appendChild(a);
      a.click();
      document.body.removeChild(a);
      URL.revokeObjectURL(url);
      showToast('Downloaded Word document (synthesis_report.doc)', 'success');
    } else {
      showToast('Failed to export Word document', 'error');
    }
  } catch (err) {
    showToast(`Error downloading Word document: ${err.message}`, 'error');
  }
}

// -------------------------------------------------------------
// 7. Interactive Chat Workflow Mode (Secondary Tab)
// -------------------------------------------------------------
function setupChatMode() {
  elements.tabModeQb.addEventListener('click', () => switchMode('qb'));
  elements.tabModeChat.addEventListener('click', () => switchMode('chat'));

  elements.chatTopKInput.addEventListener('input', (e) => {
    elements.chatTopKVal.textContent = e.target.value;
  });

  elements.chatClearBtn.addEventListener('click', () => {
    elements.chatMessages.innerHTML = '';
    elements.chatMessages.appendChild(elements.chatWelcomeMessage);
    showToast('Chat history cleared.', 'info');
  });

  elements.chatForm.addEventListener('submit', async (e) => {
    e.preventDefault();
    const query = elements.chatInput.value.trim();
    if (!query || query.length < 3 || state.isChatQuerying) return;

    if (elements.chatWelcomeMessage.parentNode === elements.chatMessages) {
      elements.chatWelcomeMessage.remove();
    }

    appendChatUserMessage(query);
    elements.chatInput.value = '';

    const loadingId = 'loading_' + Date.now();
    appendChatLoadingMessage(loadingId);

    state.isChatQuerying = true;
    elements.chatSendBtn.disabled = true;

    try {
      const payload = {
        question: query,
        top_k: parseInt(elements.chatTopKInput.value, 10),
      };
      if (elements.chatDocFilterSelect.value) {
        payload.doc_id = elements.chatDocFilterSelect.value;
      }

      const res = await fetch('/query', {
        method: 'POST',
        headers: getHeaders({ 'Content-Type': 'application/json' }),
        body: JSON.stringify(payload),
      });

      const loadingElem = document.getElementById(loadingId);
      if (loadingElem) loadingElem.remove();

      if (res.status === 200) {
        const data = await res.json();
        appendChatAssistantMessage(data);
      } else {
        const err = await res.json().catch(() => ({ detail: res.statusText }));
        appendChatErrorMessage(err.detail || err.title || `Error ${res.status}`);
      }
    } catch (err) {
      const loadingElem = document.getElementById(loadingId);
      if (loadingElem) loadingElem.remove();
      appendChatErrorMessage(`Network error querying backend: ${err.message}`);
    } finally {
      state.isChatQuerying = false;
      elements.chatSendBtn.disabled = false;
      elements.chatMessages.scrollTop = elements.chatMessages.scrollHeight;
    }
  });
}

function switchMode(mode) {
  state.activeMode = mode;
  if (mode === 'qb') {
    elements.tabModeQb.className = 'px-3.5 py-1.5 rounded-lg bg-blue-600 text-white shadow-sm flex items-center gap-1.5 transition-all';
    elements.tabModeChat.className = 'px-3.5 py-1.5 rounded-lg text-slate-400 hover:text-white flex items-center gap-1.5 transition-all';
    elements.qbWorkflowView.classList.remove('hidden');
    elements.chatWorkflowView.classList.add('hidden');
  } else {
    elements.tabModeChat.className = 'px-3.5 py-1.5 rounded-lg bg-blue-600 text-white shadow-sm flex items-center gap-1.5 transition-all';
    elements.tabModeQb.className = 'px-3.5 py-1.5 rounded-lg text-slate-400 hover:text-white flex items-center gap-1.5 transition-all';
    elements.chatWorkflowView.classList.remove('hidden');
    elements.qbWorkflowView.classList.add('hidden');
  }
}

function updateChatDocFilter() {
  const select = elements.chatDocFilterSelect;
  const currentVal = select.value;
  select.innerHTML = '<option value="">All Indexed Documents</option>';

  state.refDocuments.forEach(doc => {
    const opt = document.createElement('option');
    opt.value = doc.doc_id;
    opt.textContent = `${doc.filename} (${doc.chunk_count} chunks)`;
    if (doc.doc_id === currentVal) opt.selected = true;
    select.appendChild(opt);
  });
}

function appendChatUserMessage(text) {
  const div = document.createElement('div');
  div.className = 'flex justify-end';
  div.innerHTML = `<div class="chat-bubble-user p-4 max-w-xl text-xs leading-relaxed shadow-lg">${escapeHtml(text)}</div>`;
  elements.chatMessages.appendChild(div);
  elements.chatMessages.scrollTop = elements.chatMessages.scrollHeight;
}

function appendChatLoadingMessage(id) {
  const div = document.createElement('div');
  div.id = id;
  div.className = 'flex items-start gap-3';
  div.innerHTML = `
    <div class="w-8 h-8 rounded-lg bg-blue-500/10 text-blue-400 flex items-center justify-center shrink-0">
      <span class="material-symbols-rounded text-lg animate-spin">progress_activity</span>
    </div>
    <div class="chat-bubble-ai p-4 max-w-xl text-xs text-slate-400 flex items-center gap-2">
      <span>Searching reference knowledge & synthesizing answer...</span>
    </div>
  `;
  elements.chatMessages.appendChild(div);
  elements.chatMessages.scrollTop = elements.chatMessages.scrollHeight;
}

function appendChatAssistantMessage(data) {
  const div = document.createElement('div');
  div.className = 'flex items-start gap-3';
  const lat = data.latency || {};
  const tok = data.tokens || {};
  const sources = data.sources || [];

  let sourcesHtml = '';
  if (sources.length > 0) {
    sourcesHtml = `
      <div class="mt-3 pt-3 border-t border-slate-800">
        <details class="group">
          <summary class="cursor-pointer text-[11px] font-mono text-slate-400 hover:text-white flex items-center gap-1 select-none">
            <span class="material-symbols-rounded text-sm group-open:rotate-90 transition-transform">chevron_right</span>
            <span>Retrieved Grounded Sources (${sources.length})</span>
          </summary>
          <div class="mt-2 space-y-2">
            ${sources.map(s => {
              const simPct = Math.round(s.similarity_score * 100);
              return `
                <div class="bg-slate-900/80 p-2.5 rounded-lg border border-slate-800 text-[11px]">
                  <div class="flex items-center justify-between gap-2 mb-1">
                    <span class="font-mono text-slate-300 truncate">${escapeHtml(s.source_file)} &bull; Chunk ${s.chunk_index}</span>
                    <span class="px-1.5 py-0.5 rounded font-mono text-[10px] font-semibold bg-emerald-500/10 text-emerald-400 border border-emerald-500/20">
                      ${simPct}% Match
                    </span>
                  </div>
                  <p class="text-slate-400 text-xs italic font-sans leading-relaxed">"${escapeHtml(s.text_preview)}"</p>
                </div>
              `;
            }).join('')}
          </div>
        </details>
      </div>
    `;
  }

  div.innerHTML = `
    <div class="w-8 h-8 rounded-lg bg-gradient-to-br from-blue-600 to-indigo-600 text-white flex items-center justify-center shrink-0 shadow-md">
      <span class="material-symbols-rounded text-lg">smart_toy</span>
    </div>
    <div class="chat-bubble-ai p-4 max-w-xl text-xs leading-relaxed text-slate-100 shadow-xl flex-1">
      <div class="prose prose-invert prose-xs max-w-none mb-3">
        ${formatMarkdown(data.answer || 'No answer generated.')}
      </div>
      <div class="flex items-center gap-3 pt-2 border-t border-slate-800/80 text-[10px] font-mono text-slate-400 flex-wrap">
        <span>⏱️ ${lat.total_ms || 0}ms</span>
        <span>📑 ${data.retrieved_chunks || 0} chunks</span>
        <span>🪙 ${tok.total_tokens || 0} tokens</span>
      </div>
      ${sourcesHtml}
    </div>
  `;

  elements.chatMessages.appendChild(div);
  elements.chatMessages.scrollTop = elements.chatMessages.scrollHeight;
}

function appendChatErrorMessage(errText) {
  const div = document.createElement('div');
  div.className = 'flex items-start gap-3';
  div.innerHTML = `
    <div class="w-8 h-8 rounded-lg bg-red-500/10 text-red-400 flex items-center justify-center shrink-0">
      <span class="material-symbols-rounded text-lg">error</span>
    </div>
    <div class="bg-red-950/40 border border-red-800/60 p-4 rounded-xl max-w-xl text-xs text-red-200">
      ${escapeHtml(errText)}
    </div>
  `;
  elements.chatMessages.appendChild(div);
  elements.chatMessages.scrollTop = elements.chatMessages.scrollHeight;
}

// -------------------------------------------------------------
// 8. Modals & Settings Management
// -------------------------------------------------------------
function setupModals() {
  // Operator Modal
  elements.operatorBtn.addEventListener('click', () => {
    elements.operatorInput.value = state.operator;
    elements.operatorModal.classList.remove('hidden');
  });

  elements.closeOperatorBtn.addEventListener('click', () => {
    elements.operatorModal.classList.add('hidden');
  });

  elements.saveOperatorBtn.addEventListener('click', () => {
    const name = elements.operatorInput.value.trim() || 'Workspace User';
    state.operator = name;
    localStorage.setItem('rag_operator_name', name);
    elements.operatorLabel.textContent = name;
    elements.operatorModal.classList.add('hidden');
    showToast(`Operator updated to: ${name}`, 'success');
  });

  // API Key Modal
  elements.openApiKeyBtn.addEventListener('click', () => {
    elements.apiKeyInput.value = state.apiKey;
    elements.apiKeyModal.classList.remove('hidden');
  });

  elements.closeApiKeyBtn.addEventListener('click', () => {
    elements.apiKeyModal.classList.add('hidden');
  });

  elements.saveApiKeyBtn.addEventListener('click', () => {
    const key = elements.apiKeyInput.value.trim();
    state.apiKey = key;
    localStorage.setItem('rag_api_key', key);
    elements.apiKeyModal.classList.add('hidden');
    showToast(key ? 'Backend API Key saved.' : 'API Key cleared.', 'success');
    checkHealth();
    fetchDocuments();
    fetchMetrics();
  });

  // Reset Workflow Button
  elements.resetWorkflowBtn.addEventListener('click', () => {
    if (!confirm('Reset current session? This will clear the Question Bank and synthesis preview.')) return;
    clearQuestionBank();
    elements.bwDocumentPreview.innerHTML = `
      <div class="text-center py-12 text-slate-400 text-xs font-sans">
        Complete Steps 1, 2, and 3 above to generate your Answer Document.
      </div>
    `;
    if (elements.wordDocumentPreview) {
      elements.wordDocumentPreview.innerHTML = `
        <div class="text-center py-12 text-slate-400 text-xs font-sans">
          Complete Steps 1, 2, and 3 above to preview the Word DOCX layout.
        </div>
      `;
    }
    if (elements.mdDocumentPreview) {
      elements.mdDocumentPreview.innerHTML = `
        <div class="text-center py-12 text-slate-400 text-xs font-sans">
          Complete Steps 1, 2, and 3 above to inspect the Markdown syntax.
        </div>
      `;
    }
    elements.stepBadge1.className = 'step-pill step-active';
    elements.stepBadge2.className = 'step-pill step-pending';
    elements.stepBadge3.className = 'step-pill step-pending';
    elements.stepBadge4.className = 'step-pill step-pending';

    elements.step2Card.className = 'glass-panel p-5 flex flex-col gap-4 border-l-4 border-l-slate-700 shadow-xl opacity-60 pointer-events-none transition-all';
    elements.step3Card.className = 'glass-panel p-5 flex flex-col gap-4 border-l-4 border-l-slate-700 shadow-xl opacity-60 pointer-events-none transition-all';
    elements.step4Card.className = 'glass-panel p-5 flex flex-col gap-4 border-l-4 border-l-slate-700 shadow-xl opacity-60 pointer-events-none transition-all';
    showToast('Workflow reset to Step 1.', 'info');
  });
}

// -------------------------------------------------------------
// Utilities
// -------------------------------------------------------------
function escapeHtml(str) {
  if (!str) return '';
  return str
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#039;');
}

function formatMarkdown(text) {
  if (!text) return '';
  let formatted = escapeHtml(text);
  formatted = formatted.replace(/\*\*(.*?)\*\*/g, '<strong>$1</strong>');
  formatted = formatted.replace(/`([^`]+)`/g, '<code class="bg-slate-800 text-blue-300 px-1 py-0.5 rounded font-mono text-[11px]">$1</code>');
  formatted = formatted.replace(/\n/g, '<br>');
  return formatted;
}

// -------------------------------------------------------------
// Initialization
// -------------------------------------------------------------
document.addEventListener('DOMContentLoaded', () => {
  elements.operatorLabel.textContent = state.operator;

  setupQbHandlers();
  setupRefHandlers();
  setupSynthesisHandlers();
  setupChatMode();
  setupModals();

  // Initial Data Fetch
  checkHealth();
  fetchMetrics();
  fetchDocuments();

  // Periodic Polling
  setInterval(checkHealth, 12000);
  setInterval(fetchMetrics, 10000);
});
