<template>
  <div class="page assistant-page">
    <div class="assistant-shell">
      <aside class="session-bar panel">
        <div class="session-head">
          <div>
            <div class="panel-title">对话记录</div>
            <div class="panel-sub">历史问答与来源</div>
          </div>
          <el-button type="primary" size="small" circle @click="newChat">
            <el-icon><Plus /></el-icon>
          </el-button>
        </div>
        <div class="session-list">
          <div
            v-for="item in sessions"
            :key="item.id"
            class="session-item"
            :class="{ active: item.id === sessionId }"
            @click="loadSession(item.id)"
          >
            <el-icon><ChatLineRound /></el-icon>
            <div class="session-text">
              <strong>{{ item.title }}</strong>
              <span>{{ item.message_count }} 条消息</span>
            </div>
            <el-icon class="session-del" @click.stop="removeSession(item)"><Delete /></el-icon>
          </div>
          <div v-if="!sessions.length" class="session-empty">暂无历史对话</div>
        </div>
        <div class="session-foot">
          <div class="kb-line"><span class="pulse"></span>知识库已连接</div>
          <div class="kb-meta">{{ kbStats.documents || 0 }} 篇文档 · {{ kbStats.chunks || 0 }} 个片段</div>
        </div>
      </aside>

      <section class="chat-main panel">
        <header class="chat-head">
          <div class="assistant-identity">
            <div class="assistant-avatar"><el-icon><MagicStick /></el-icon></div>
            <div>
              <strong>实验室知识助手</strong>
              <span>基于 RAG 的设备制度与操作规程问答</span>
            </div>
          </div>
          <div class="model-badges">
            <span class="model-badge">{{ activeModel }}</span>
            <span class="model-badge ghost">bge-m3</span>
            <span class="model-badge ghost">混合检索</span>
          </div>
        </header>

        <div ref="messagesRef" class="messages">
          <div v-if="!messages.length" class="welcome">
            <div class="welcome-orb"><el-icon><ChatDotRound /></el-icon></div>
            <h2>有什么实验室问题，直接问我</h2>
            <p>我会先检索实验室制度、设备手册与安全规范，再依据原文回答，并标注引用来源。</p>
            <div class="suggest-grid">
              <button v-for="item in suggestions" :key="item" class="suggest-card" @click="ask(item)">
                <el-icon><ArrowRight /></el-icon>
                <span>{{ item }}</span>
              </button>
            </div>
          </div>

          <template v-for="(message, index) in messages" :key="index">
            <div v-if="message.role === 'user'" class="msg-row user">
              <div class="bubble user-bubble">{{ message.content }}</div>
              <div class="msg-avatar user-avatar">{{ auth.initials }}</div>
            </div>
            <div v-else class="msg-row assistant">
              <div class="msg-avatar ai-avatar"><el-icon><MagicStick /></el-icon></div>
              <div class="assistant-block">
                <div class="bubble ai-bubble" v-html="renderAnswer(message.content)"></div>
                <div class="msg-meta">
                  <span v-if="message.streaming" class="streaming-label"><i></i>正在生成</span>
                  <span v-if="message.latency_ms">{{ (message.latency_ms / 1000).toFixed(1) }} s</span>
                  <span v-if="message.mode">{{ modeLabel(message.mode) }}</span>
                </div>
                <div v-if="message.citations?.length" class="citation-wrap">
                  <div class="citation-title"><el-icon><Link /></el-icon>参考来源</div>
                  <div class="citation-list">
                    <button
                      v-for="cite in message.citations"
                      :key="cite.index"
                      class="citation-card"
                      @click="openCitation(cite)"
                    >
                      <span class="cite-index">[{{ cite.index }}]</span>
                      <div>
                        <strong>{{ cite.document_title }}</strong>
                        <span>{{ cite.section }}</span>
                      </div>
                      <el-icon><View /></el-icon>
                    </button>
                  </div>
                </div>
              </div>
            </div>
          </template>

          <div v-if="thinking" class="msg-row assistant">
            <div class="msg-avatar ai-avatar"><el-icon><MagicStick /></el-icon></div>
            <div class="bubble ai-bubble thinking">
              <span></span><span></span><span></span>
              <em>正在检索知识库并生成回答…</em>
            </div>
          </div>
        </div>

        <div class="composer">
          <el-input
            v-model="question"
            type="textarea"
            :autosize="{ minRows: 1, maxRows: 4 }"
            resize="none"
            placeholder="例如：高速离心机使用前需要做哪些检查？"
            :disabled="requesting"
            @keydown.enter.exact.prevent="send"
          />
          <div class="composer-actions">
            <span class="composer-tip">Enter 发送 · Shift + Enter 换行 · 回答仅供参考</span>
            <el-button type="primary" :loading="requesting" :disabled="!question.trim() || requesting" @click="send">
              <el-icon><Promotion /></el-icon>发送
            </el-button>
          </div>
        </div>
      </section>

      <aside class="side-info">
        <section class="panel side-card">
          <div class="side-title">知识覆盖</div>
          <div class="coverage">
            <div class="coverage-ring">
              <strong>{{ kbStats.ready_documents || 0 }}</strong>
              <span>篇可用文档</span>
            </div>
            <div class="coverage-list">
              <div><i class="dot blue"></i>设备操作规程</div>
              <div><i class="dot green"></i>实验室管理制度</div>
              <div><i class="dot amber"></i>安全与应急规范</div>
            </div>
          </div>
        </section>

        <section class="panel side-card">
          <div class="side-title">回答机制</div>
          <div class="flow">
            <div class="flow-step"><b>1</b><span>问题向量化</span></div>
            <div class="flow-step"><b>2</b><span>向量 + BM25 召回</span></div>
            <div class="flow-step"><b>3</b><span>RRF 融合排序</span></div>
            <div class="flow-step"><b>4</b><span>大模型带引用生成</span></div>
          </div>
        </section>

        <section class="panel side-card tip-card">
          <div class="tip-icon"><el-icon><Warning /></el-icon></div>
          <p>回答基于知识库原文生成，涉及高压、高温、生物样本等高风险操作时，请同时遵守现场管理员要求。</p>
        </section>

        <section class="panel side-card kb-card">
          <div class="kb-card-head"><span class="pulse"></span>RAG 知识库在线</div>
          <p>制度、设备手册与安全规范已向量化，可带引用问答。</p>
        </section>
      </aside>
    </div>

    <el-dialog v-model="citationVisible" title="引用原文" width="640px">
      <template v-if="currentCitation">
        <div class="cite-dialog-head">
          <span class="cite-index">[{{ currentCitation.index }}]</span>
          <div>
            <strong>{{ currentCitation.document_title }}</strong>
            <span>{{ currentCitation.section }}</span>
          </div>
          <el-tag size="small" effect="plain">相关度 {{ currentCitation.score.toFixed(4) }}</el-tag>
        </div>
        <div v-if="citationLoading" class="cite-loading">正在读取原文…</div>
        <div v-else class="cite-content">{{ currentCitation.content }}</div>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { chatApi, knowledgeApi } from '@/api'
import { useAuthStore } from '@/stores/auth'
import type { ChatSession, Citation } from '@/types'

const auth = useAuthStore()
const messagesRef = ref<HTMLElement>()
const sessions = ref<ChatSession[]>([])
const sessionId = ref<number | null>(null)
const messages = ref<any[]>([])
const question = ref('')
const thinking = ref(false)
const requesting = ref(false)
const suggestions = ref<string[]>([])
const kbStats = reactive<Record<string, any>>({})
const citationVisible = ref(false)
const citationLoading = ref(false)
const currentCitation = ref<Citation | null>(null)
let activeController: AbortController | null = null
let activeRequestId = 0
let sessionLoadId = 0

const activeModel = computed(() => {
  for (let i = messages.value.length - 1; i >= 0; i -= 1) {
    const item = messages.value[i]
    if (item.role === 'assistant' && item.model) return item.model
  }
  return '默认模型'
})

const defaultSuggestions = [
  '预约设备需要提前几天？审批流程是什么？',
  '高速离心机使用前要做哪些检查？',
  '紫外可见分光光度计如何校准？',
  '实验室发生设备故障应该怎么处理？',
]

function modeLabel(mode?: string) {
  if (!mode) return ''
  if (mode.startsWith('llm:')) return `大模型 · ${mode.split(':')[1]}`
  if (mode === 'extractive_fallback') return '检索摘要模式'
  if (mode === 'no_context') return '无相关资料'
  if (mode === 'local') return '内置说明'
  return mode
}

function escapeHtml(text: string) {
  return text.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
}

function renderAnswer(text: string) {
  let html = escapeHtml(text || '')
  html = html.replace(/\*\*(.+?)\*\*/g, '<strong>$1</strong>')
  html = html.replace(/\[(\d+)\]/g, '<span class="cite-ref">[$1]</span>')
  return html
    .split('\n')
    .map((line) => {
      const trimmed = line.trim()
      if (!trimmed) return '<div class="md-gap"></div>'
      if (/^#{1,4}\s+/.test(trimmed)) return `<div class="md-h">${trimmed.replace(/^#+\s+/, '')}</div>`
      if (/^[-*]\s+/.test(trimmed)) return `<div class="md-li">${trimmed.replace(/^[-*]\s+/, '')}</div>`
      if (/^\d+\.\s+/.test(trimmed)) return `<div class="md-num">${trimmed}</div>`
      return `<p>${trimmed}</p>`
    })
    .join('')
}

function scrollToBottom() {
  nextTick(() => {
    if (messagesRef.value) messagesRef.value.scrollTop = messagesRef.value.scrollHeight
  })
}

async function loadSessions() {
  const { data } = await chatApi.sessions()
  sessions.value = data
}

function cancelActiveRequest() {
  activeRequestId += 1
  if (activeController) {
    activeController.abort()
    activeController = null
  }
  requesting.value = false
  thinking.value = false
}

async function loadSession(id: number) {
  cancelActiveRequest()
  const loadId = ++sessionLoadId
  const { data } = await chatApi.session(id)
  if (loadId !== sessionLoadId) return
  sessionId.value = id
  messages.value = data.messages.map((item: any) => ({
    ...item,
    citations: item.citations ? JSON.parse(item.citations) : [],
  }))
  scrollToBottom()
}

function newChat() {
  cancelActiveRequest()
  sessionLoadId += 1
  sessionId.value = null
  messages.value = []
  question.value = ''
}

onBeforeUnmount(() => {
  cancelActiveRequest()
  sessionLoadId += 1
})

async function send() {
  const text = question.value.trim()
  if (!text || requesting.value) return
  const requestId = ++activeRequestId
  const controller = new AbortController()
  activeController = controller
  requesting.value = true
  thinking.value = true
  messages.value.push({ role: 'user', content: text })
  question.value = ''
  scrollToBottom()

  const isCurrent = () => requestId === activeRequestId
  let assistant: any = null
  let meta: { session_id: number; citations: Citation[] } | null = null
  const ensureAssistant = () => {
    if (assistant) return assistant
    thinking.value = false
    assistant = reactive({
      role: 'assistant',
      content: '',
      citations: meta?.citations || [],
      latency_ms: 0,
      mode: '',
      streaming: true,
    })
    messages.value.push(assistant)
    return assistant
  }

  try {
    await chatApi.stream(text, sessionId.value, 6, {
      onMeta: (data) => {
        if (!isCurrent()) return
        meta = data
        sessionId.value = data.session_id
      },
      onDelta: (delta) => {
        if (!isCurrent()) return
        const item = ensureAssistant()
        item.content += delta
        scrollToBottom()
      },
      onDone: (data) => {
        if (!isCurrent()) return
        const item = ensureAssistant()
        item.content = data.answer || item.content
        item.citations = data.citations
        item.latency_ms = data.latency_ms
        item.mode = data.mode
        item.model = data.model
        item.streaming = false
        sessionId.value = data.session_id
        loadSessions()
        scrollToBottom()
      },
    }, controller.signal)
  } catch (error: any) {
    if (!isCurrent() || error?.name === 'AbortError') return
    if (assistant) {
      assistant.streaming = false
      if (!assistant.content) {
        assistant.content = '抱歉，本次回答生成失败，请稍后重试，或联系实验室管理员。'
      }
    } else {
      messages.value.push({
        role: 'assistant',
        content: '抱歉，本次回答生成失败，请稍后重试，或联系实验室管理员。',
        citations: [],
      })
    }
    ElMessage.error(error?.message || '回答生成失败，请稍后重试')
  } finally {
    if (!isCurrent()) return
    requesting.value = false
    thinking.value = false
    if (assistant) assistant.streaming = false
    activeController = null
    scrollToBottom()
  }
}

function ask(text: string) {
  question.value = text
  send()
}

async function removeSession(item: ChatSession) {
  await ElMessageBox.confirm(`确定删除对话「${item.title}」吗？`, '删除对话', { type: 'warning' })
  await chatApi.deleteSession(item.id)
  if (sessionId.value === item.id) newChat()
  loadSessions()
  ElMessage.success('对话已删除')
}

async function openCitation(cite: Citation) {
  currentCitation.value = cite
  citationVisible.value = true
  if (!cite.chunk_id) return
  citationLoading.value = true
  try {
    const { data } = await knowledgeApi.chunk(cite.chunk_id)
    if (currentCitation.value === cite && data?.content) {
      currentCitation.value = { ...cite, content: data.content }
    }
  } catch {
    // 旧会话或片段已删除时保留引用摘要
  } finally {
    citationLoading.value = false
  }
}

const route = useRoute()

onMounted(async () => {
  const [sug, kb] = await Promise.all([chatApi.suggestions(), knowledgeApi.stats()])
  suggestions.value = sug.data.items?.length ? sug.data.items : defaultSuggestions
  Object.assign(kbStats, kb.data)
  loadSessions()
  if (typeof route.query.q === 'string' && route.query.q.trim()) {
    ask(route.query.q.trim())
  }
})
</script>

<style scoped>
.assistant-page {
  height: calc(100vh - 68px);
  overflow: hidden;
  display: flex;
  flex-direction: column;
}
.assistant-shell {
  flex: 1;
  min-height: 0;
  display: grid;
  grid-template-columns: 238px minmax(0, 1fr) 280px;
  gap: 16px;
}
.session-bar {
  display: flex;
  flex-direction: column;
  min-height: 0;
  padding: 16px 12px;
}
.session-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  padding: 4px 6px 14px;
  border-bottom: 1px solid #f1f5f9;
}
.session-list {
  flex: 1;
  overflow-y: auto;
  padding-top: 8px;
}
.session-item {
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 9px 9px;
  border-radius: 9px;
  cursor: pointer;
  color: #64748b;
}
.session-item:hover {
  background: #f8fafc;
}
.session-item.active {
  background: #eff6ff;
  color: #1d4ed8;
}
.session-item > .el-icon:first-child {
  font-size: 14px;
}
.session-text {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.session-text strong {
  font-size: 11.5px;
  font-weight: 600;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.session-text span {
  font-size: 9.5px;
  color: #cbd5e1;
}
.session-del {
  opacity: 0;
  font-size: 13px;
  color: #94a3b8;
}
.session-item:hover .session-del {
  opacity: 1;
}
.session-empty {
  padding: 26px 10px;
  text-align: center;
  color: #cbd5e1;
  font-size: 11px;
}
.session-foot {
  padding: 12px 8px 2px;
  border-top: 1px solid #f1f5f9;
}
.kb-line {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 10.5px;
  color: #059669;
  font-weight: 700;
}
.pulse {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: #10b981;
}
.kb-meta {
  margin-top: 5px;
  font-size: 9.5px;
  color: #cbd5e1;
}
.chat-main {
  display: flex;
  flex-direction: column;
  min-height: 0;
  overflow: hidden;
}
.chat-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 14px;
  padding: 14px 20px;
  border-bottom: 1px solid #f1f5f9;
}
.assistant-identity {
  display: flex;
  align-items: center;
  gap: 11px;
}
.assistant-avatar {
  width: 40px;
  height: 40px;
  border-radius: 12px;
  color: #fff;
  background: linear-gradient(135deg, #7c3aed, #2563eb);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 20px;
  box-shadow: 0 10px 22px -14px rgba(124, 58, 237, 0.9);
}
.assistant-identity div:last-child {
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.assistant-identity strong {
  font-size: 13.5px;
  color: #0f172a;
}
.assistant-identity span {
  font-size: 10.5px;
  color: #94a3b8;
}
.model-badges {
  display: flex;
  gap: 6px;
}
.model-badge {
  font-size: 9.5px;
  padding: 3px 8px;
  border-radius: 999px;
  background: #eff6ff;
  color: #1d4ed8;
  font-weight: 600;
  white-space: nowrap;
}
.model-badge.ghost {
  background: #f8fafc;
  color: #94a3b8;
}
.messages {
  flex: 1;
  overflow-y: auto;
  padding: 24px 26px;
  background: linear-gradient(180deg, #fff 0%, #fbfdff 100%);
}
.welcome {
  max-width: 660px;
  margin: 46px auto 0;
  text-align: center;
}
.welcome-orb {
  width: 74px;
  height: 74px;
  margin: 0 auto 18px;
  border-radius: 24px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 34px;
  color: #fff;
  background: linear-gradient(140deg, #7c3aed, #2563eb 70%);
  box-shadow: 0 22px 46px -26px rgba(79, 70, 229, 0.9);
}
.welcome h2 {
  margin: 0 0 8px;
  font-size: 21px;
  color: #0f172a;
}
.welcome p {
  margin: 0 auto;
  max-width: 520px;
  color: #94a3b8;
  font-size: 12.5px;
  line-height: 1.9;
}
.suggest-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
  margin-top: 26px;
  text-align: left;
}
.suggest-card {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  padding: 12px 14px;
  border: 1px solid #e8eef7;
  border-radius: 12px;
  background: #fff;
  cursor: pointer;
  font-family: inherit;
  font-size: 11.5px;
  line-height: 1.6;
  color: #475569;
  transition: all 0.18s ease;
}
.suggest-card:hover {
  border-color: #bfdbfe;
  background: #f8fbff;
  color: #1d4ed8;
  transform: translateY(-1px);
}
.suggest-card .el-icon {
  margin-top: 2px;
  color: #93c5fd;
}
.msg-row {
  display: flex;
  gap: 10px;
  margin-bottom: 22px;
  align-items: flex-start;
}
.msg-row.user {
  justify-content: flex-end;
}
.msg-avatar {
  width: 32px;
  height: 32px;
  border-radius: 10px;
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 14px;
  font-weight: 700;
}
.user-avatar {
  background: #dbeafe;
  color: #1d4ed8;
}
.ai-avatar {
  background: linear-gradient(135deg, #7c3aed, #2563eb);
  color: #fff;
}
.bubble {
  max-width: 78%;
  padding: 12px 15px;
  border-radius: 14px;
  font-size: 12.5px;
  line-height: 1.9;
}
.user-bubble {
  background: linear-gradient(135deg, #2563eb, #1d4ed8);
  color: #fff;
  border-top-right-radius: 4px;
  white-space: pre-wrap;
}
.assistant-block {
  max-width: 80%;
}
.ai-bubble {
  background: #fff;
  border: 1px solid #eef2f7;
  border-top-left-radius: 4px;
  color: #334155;
  box-shadow: 0 8px 22px -20px rgba(15, 23, 42, 0.3);
}
.ai-bubble :deep(p) {
  margin: 0 0 6px;
}
.ai-bubble :deep(p:last-child) {
  margin-bottom: 0;
}
.ai-bubble :deep(.md-h) {
  margin: 10px 0 5px;
  font-weight: 700;
  color: #0f172a;
  font-size: 13px;
}
.ai-bubble :deep(.md-li) {
  position: relative;
  padding-left: 13px;
  margin: 3px 0;
}
.ai-bubble :deep(.md-li)::before {
  content: "";
  position: absolute;
  left: 2px;
  top: 10px;
  width: 4px;
  height: 4px;
  border-radius: 50%;
  background: #93c5fd;
}
.ai-bubble :deep(.md-num) {
  margin: 4px 0;
  padding-left: 4px;
}
.ai-bubble :deep(.md-gap) {
  height: 5px;
}
.ai-bubble :deep(.cite-ref) {
  color: #2563eb;
  font-weight: 700;
  font-size: 11px;
  background: #eff6ff;
  padding: 0 3px;
  border-radius: 4px;
}
.ai-bubble :deep(strong) {
  color: #0f172a;
}
.msg-meta {
  display: flex;
  gap: 10px;
  margin: 5px 3px 0;
  color: #cbd5e1;
  font-size: 9.5px;
}
.streaming-label {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  color: #3b82f6;
}
.streaming-label i {
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: #3b82f6;
  animation: stream-pulse 1s ease-in-out infinite;
}
@keyframes stream-pulse {
  0%, 100% { opacity: 0.25; }
  50% { opacity: 1; }
}
.citation-wrap {
  margin-top: 9px;
}
.citation-title {
  display: flex;
  align-items: center;
  gap: 5px;
  margin-bottom: 6px;
  font-size: 10px;
  color: #94a3b8;
  font-weight: 600;
}
.citation-list {
  display: flex;
  flex-wrap: wrap;
  gap: 7px;
}
.citation-card {
  display: flex;
  align-items: center;
  gap: 7px;
  max-width: 100%;
  padding: 7px 10px;
  border: 1px solid #e8eef7;
  border-radius: 9px;
  background: #fbfdff;
  cursor: pointer;
  font-family: inherit;
  text-align: left;
  transition: all 0.15s ease;
}
.citation-card:hover {
  border-color: #bfdbfe;
  background: #eff6ff;
}
.cite-index {
  font-size: 9px;
  color: #1d4ed8;
  background: #dbeafe;
  padding: 2px 5px;
  border-radius: 4px;
  font-weight: 700;
  flex-shrink: 0;
}
.citation-card div {
  display: flex;
  flex-direction: column;
  min-width: 0;
}
.citation-card strong {
  font-size: 10.5px;
  color: #334155;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.citation-card span {
  font-size: 9px;
  color: #94a3b8;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.citation-card .el-icon {
  color: #cbd5e1;
  font-size: 12px;
}
.thinking {
  display: flex;
  align-items: center;
  gap: 4px;
  color: #94a3b8;
  font-size: 11.5px;
}
.thinking span {
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: #93c5fd;
  animation: bounce 1.2s infinite;
}
.thinking span:nth-child(2) {
  animation-delay: 0.15s;
}
.thinking span:nth-child(3) {
  animation-delay: 0.3s;
}
.thinking em {
  font-style: normal;
  margin-left: 5px;
}
@keyframes bounce {
  0%, 80%, 100% {
    transform: translateY(0);
    opacity: 0.5;
  }
  40% {
    transform: translateY(-4px);
    opacity: 1;
  }
}
.composer {
  padding: 13px 18px 15px;
  border-top: 1px solid #f1f5f9;
  background: #fff;
}
.composer :deep(.el-textarea__inner) {
  border-radius: 12px;
  padding: 11px 13px;
  box-shadow: 0 0 0 1px #e8eef7 inset;
  background: #fbfdff;
}
.composer-actions {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-top: 9px;
}
.composer-tip {
  font-size: 9.5px;
  color: #cbd5e1;
}
.side-info {
  display: grid;
  gap: 14px;
  align-content: start;
  overflow-y: auto;
}
.side-card {
  padding: 18px;
}
.side-title {
  font-size: 12.5px;
  font-weight: 700;
  color: #0f172a;
  margin-bottom: 13px;
}
.coverage {
  display: flex;
  align-items: center;
  gap: 16px;
}
.coverage-ring {
  width: 84px;
  height: 84px;
  border-radius: 50%;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  background: radial-gradient(circle at 50% 40%, #eff6ff, #dbeafe);
  border: 6px solid #fff;
  box-shadow: 0 0 0 1px #dbeafe;
}
.coverage-ring strong {
  font-size: 20px;
  color: #1d4ed8;
}
.coverage-ring span {
  font-size: 8.5px;
  color: #60a5fa;
}
.coverage-list {
  display: grid;
  gap: 8px;
  font-size: 10.5px;
  color: #64748b;
}
.coverage-list div {
  display: flex;
  align-items: center;
  gap: 7px;
}
.dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
}
.dot.blue {
  background: #3b82f6;
}
.dot.green {
  background: #10b981;
}
.dot.amber {
  background: #f59e0b;
}
.flow {
  display: grid;
  gap: 9px;
}
.flow-step {
  display: flex;
  align-items: center;
  gap: 9px;
  font-size: 10.5px;
  color: #64748b;
}
.flow-step b {
  width: 20px;
  height: 20px;
  border-radius: 7px;
  background: #f1f5f9;
  color: #475569;
  font-size: 9.5px;
  display: flex;
  align-items: center;
  justify-content: center;
}
.tip-card {
  display: flex;
  gap: 10px;
  background: #fffbeb;
  border-color: #fde68a;
}
.tip-icon {
  color: #d97706;
  font-size: 17px;
  flex-shrink: 0;
}
.tip-card p {
  margin: 0;
  color: #78716c;
  font-size: 10.5px;
  line-height: 1.8;
}

.kb-card {
  padding: 18px;
}

.kb-card-head {
  display: flex;
  align-items: center;
  gap: 7px;
  color: #0f172a;
  font-size: 12.5px;
  font-weight: 700;
}

.kb-card p {
  margin: 8px 0 0;
  color: #64748b;
  font-size: 10.5px;
  line-height: 1.8;
}
.cite-dialog-head {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 12px;
  background: #f8fafc;
  border-radius: 11px;
  margin-bottom: 14px;
}
.cite-dialog-head div {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 3px;
}
.cite-dialog-head strong {
  font-size: 13px;
}
.cite-dialog-head span {
  font-size: 10.5px;
  color: #94a3b8;
}
.cite-content {
  padding: 15px;
  border: 1px solid #eef2f7;
  border-radius: 11px;
  color: #475569;
  font-size: 12.5px;
  line-height: 1.95;
  white-space: pre-wrap;
  max-height: 420px;
  overflow-y: auto;
}
.cite-loading {
  padding: 15px;
  color: #94a3b8;
  font-size: 12.5px;
}
@media (max-width: 1250px) {
  .assistant-shell {
    grid-template-columns: 220px minmax(0, 1fr);
  }
  .side-info {
    display: none;
  }
}
@media (max-width: 900px) {
  .assistant-shell {
    grid-template-columns: 1fr;
  }
  .session-bar {
    display: none;
  }
}
</style>
