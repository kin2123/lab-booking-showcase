<template>
  <div class="page">
    <div class="page-header">
      <div>
        <h1 class="page-title">知识库管理</h1>
        <p class="page-sub">上传实验室制度、设备手册与安全规范，系统自动解析、分块并向量化，供智能问答检索。</p>
      </div>
      <div class="header-actions">
        <el-button @click="openText"><el-icon><EditPen /></el-icon>录入文本</el-button>
        <el-button type="primary" @click="openUpload"><el-icon><Upload /></el-icon>上传文档</el-button>
      </div>
    </div>

    <div class="stat-grid knowledge-stats">
      <div class="stat-card">
        <div class="stat-label"><el-icon><Document /></el-icon>知识文档</div>
        <div class="stat-value">{{ stats.documents || 0 }}</div>
        <div class="stat-foot">可用 {{ stats.ready_documents || 0 }} 篇</div>
      </div>
      <div class="stat-card">
        <div class="stat-label"><el-icon><Grid /></el-icon>知识片段</div>
        <div class="stat-value">{{ stats.chunks || 0 }}</div>
        <div class="stat-foot">按语义边界切分</div>
      </div>
      <div class="stat-card">
        <div class="stat-label"><el-icon><Reading /></el-icon>字符总量</div>
        <div class="stat-value">{{ formatNumber(stats.characters) }}</div>
        <div class="stat-foot">已清洗与标准化</div>
      </div>
      <div class="stat-card">
        <div class="stat-label"><el-icon><Connection /></el-icon>向量维度</div>
        <div class="stat-value">{{ stats.dimensions || 1024 }}</div>
        <div class="stat-foot">{{ (stats.model || 'BAAI_bge-m3-1024').replace('_', '/').replace('-1024', ' · 1024 维') }}</div>
      </div>
    </div>

    <div class="panel">
      <div class="tabs-wrap">
        <el-radio-group v-model="tab">
          <el-radio-button value="docs">文档管理</el-radio-button>
          <el-radio-button value="search">检索测试</el-radio-button>
        </el-radio-group>
        <el-button :icon="Refresh" circle @click="load" />
      </div>

      <template v-if="tab === 'docs'">
        <el-table v-loading="loading" :data="documents">
          <el-table-column label="文档" min-width="280">
            <template #default="{ row }">
              <div class="doc-cell">
                <div class="doc-icon"><el-icon><Document /></el-icon></div>
                <div>
                  <strong>{{ row.title }}</strong>
                  <span>{{ (row.file_name || '手动录入').replace(/^\d+_/, '') }}</span>
                </div>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="分类" width="110">
            <template #default="{ row }"><el-tag effect="plain" round size="small">{{ row.category }}</el-tag></template>
          </el-table-column>
          <el-table-column label="分块" width="80" align="center" prop="chunk_count" />
          <el-table-column label="字符数" width="100" align="center">
            <template #default="{ row }">{{ formatNumber(row.char_count) }}</template>
          </el-table-column>
          <el-table-column label="状态" width="100">
            <template #default="{ row }">
              <el-tag :type="row.status === 'ready' ? 'success' : row.status === 'failed' ? 'danger' : 'warning'" effect="light" round size="small">
                {{ row.status === 'ready' ? '已索引' : row.status === 'failed' ? '失败' : '处理中' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="上传者" width="110" prop="uploader_name" />
          <el-table-column label="更新时间" width="150">
            <template #default="{ row }">{{ formatDate(row.updated_at) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="260" fixed="right">
            <template #default="{ row }">
              <el-button size="small" text type="primary" @click="showDetail(row)">查看</el-button>
              <el-button size="small" text @click="openEdit(row)">编辑</el-button>
              <el-button size="small" text @click="reindex(row)">重建索引</el-button>
              <el-button size="small" text type="danger" @click="remove(row)">删除</el-button>
            </template>
          </el-table-column>
          <template #empty>
            <div class="empty-state"><el-icon><Collection /></el-icon><div>暂无知识文档</div></div>
          </template>
        </el-table>
      </template>

      <template v-else>
        <div class="search-lab">
          <div class="search-bar">
            <el-input v-model="query" size="large" placeholder="输入一个实验室问题，查看混合检索召回结果" @keyup.enter="runSearch">
              <template #prefix><el-icon><Search /></el-icon></template>
            </el-input>
            <el-select v-model="mode" size="large" class="mode-select">
              <el-option label="混合检索" value="hybrid" />
              <el-option label="仅向量" value="vector" />
              <el-option label="仅 BM25" value="bm25" />
            </el-select>
            <el-button type="primary" size="large" :loading="searching" @click="runSearch">检索</el-button>
          </div>
          <div class="quick-queries">
            <span>示例：</span>
            <button v-for="item in examples" :key="item" @click="useExample(item)">{{ item }}</button>
          </div>
          <div v-if="hits.length" class="hit-list">
            <div v-for="(hit, index) in hits" :key="hit.chunk_id" class="hit-item">
              <div class="hit-rank">{{ index + 1 }}</div>
              <div class="hit-body">
                <div class="hit-head">
                  <strong>{{ hit.document_title }}</strong>
                  <span class="hit-section">{{ hit.section }}</span>
                  <div class="hit-scores">
                    <span>融合 {{ hit.score.toFixed(4) }}</span>
                    <span>向量 {{ hit.vector_score.toFixed(4) }}</span>
                    <span>BM25 {{ hit.bm25_score.toFixed(2) }}</span>
                  </div>
                </div>
                <p>{{ hit.content }}</p>
              </div>
            </div>
          </div>
          <div v-else class="empty-state">
            <el-icon><Search /></el-icon>
            <div>输入问题后查看向量与 BM25 的混合召回结果</div>
          </div>
        </div>
      </template>
    </div>

    <el-dialog v-model="uploadVisible" title="上传知识文档" width="560px" destroy-on-close>
      <el-form label-position="top">
        <el-form-item label="文档标题" required>
          <el-input v-model="uploadTitle" placeholder="如：高速离心机操作规范" />
        </el-form-item>
        <el-form-item label="文档分类">
          <el-select v-model="uploadCategory" class="w-full">
            <el-option label="设备手册" value="设备手册" />
            <el-option label="管理制度" value="管理制度" />
            <el-option label="安全规范" value="安全规范" />
            <el-option label="常见问题" value="常见问题" />
          </el-select>
        </el-form-item>
        <el-form-item label="选择文件" required>
          <el-upload
            drag
            :auto-upload="false"
            :limit="1"
            accept=".txt,.md,.pdf,.docx"
            :on-change="onFileChange"
            :on-remove="() => (uploadFile = null)"
            class="w-full"
          >
            <el-icon class="el-icon--upload"><UploadFilled /></el-icon>
            <div class="el-upload__text">拖拽文件到此处，或 <em>点击选择</em></div>
            <template #tip>
              <div class="el-upload__tip">支持 txt、md、pdf、docx，单个文件不超过 20MB</div>
            </template>
          </el-upload>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="uploadVisible = false">取消</el-button>
        <el-button type="primary" :loading="uploading" @click="submitUpload">上传并建立索引</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="textVisible" :title="editingId ? '编辑知识文档' : '录入知识文本'" width="640px" destroy-on-close>
      <el-form label-position="top">
        <div class="form-grid">
          <el-form-item label="文档标题" required><el-input v-model="textForm.title" /></el-form-item>
          <el-form-item label="分类">
            <el-select v-model="textForm.category" class="w-full">
              <el-option label="设备手册" value="设备手册" />
              <el-option label="管理制度" value="管理制度" />
              <el-option label="安全规范" value="安全规范" />
              <el-option label="常见问题" value="常见问题" />
            </el-select>
          </el-form-item>
        </div>
        <el-form-item label="正文内容" required>
          <el-input v-model="textForm.content" type="textarea" :rows="12" placeholder="支持 Markdown，使用 # 标题组织章节，便于按章节切分。" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="textVisible = false">取消</el-button>
        <el-button type="primary" :loading="uploading" @click="submitText">{{ editingId ? '保存并重建索引' : '保存并建立索引' }}</el-button>
      </template>
    </el-dialog>

    <el-drawer v-model="drawerVisible" title="文档分块预览" size="620px">
      <template v-if="currentDoc">
        <div class="doc-summary">
          <div><strong>{{ currentDoc.title }}</strong><span>{{ currentDoc.category }} · {{ currentDoc.chunk_count }} 个片段 · {{ formatNumber(currentDoc.char_count) }} 字符</span></div>
          <el-tag :type="currentDoc.status === 'ready' ? 'success' : 'warning'" round>{{ currentDoc.status }}</el-tag>
        </div>
        <div class="chunk-list">
          <div v-for="chunk in currentDoc.chunks" :key="chunk.id" class="chunk-item">
            <div class="chunk-head">
              <span class="chunk-index">#{{ chunk.chunk_index + 1 }}</span>
              <strong>{{ chunk.section }}</strong>
              <span class="soft">{{ chunk.tokens }} 字符</span>
            </div>
            <p>{{ chunk.content }}</p>
          </div>
        </div>
      </template>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox, type UploadFile } from 'element-plus'
import { Refresh, Search } from '@element-plus/icons-vue'
import { knowledgeApi } from '@/api'
import { formatDate, formatNumber } from '@/utils/format'
import type { KbDocument } from '@/types'

const tab = ref('docs')
const documents = ref<KbDocument[]>([])
const stats = reactive<Record<string, any>>({})
const loading = ref(false)
const uploading = ref(false)
const searching = ref(false)
const uploadVisible = ref(false)
const textVisible = ref(false)
const drawerVisible = ref(false)
const currentDoc = ref<KbDocument | null>(null)
const uploadFile = ref<UploadFile | null>(null)
const uploadTitle = ref('')
const uploadCategory = ref('设备手册')
const editingId = ref<number | null>(null)
const textForm = reactive({ title: '', category: '设备手册', content: '' })
const query = ref('离心机使用前如何配平')
const mode = ref('hybrid')
const hits = ref<any[]>([])
const examples = ['离心机样品如何配平？', '预约需要提前几天？', '荧光显微镜有哪些安全注意事项？', '设备损坏如何赔偿？']

async function load() {
  loading.value = true
  try {
    const [list, stat] = await Promise.all([knowledgeApi.list(), knowledgeApi.stats()])
    documents.value = list.data
    Object.assign(stats, stat.data)
  } finally {
    loading.value = false
  }
}

function onFileChange(file: UploadFile) {
  uploadFile.value = file
  if (!uploadTitle.value) uploadTitle.value = file.name.replace(/\.[^.]+$/, '')
}

function openUpload() {
  uploadFile.value = null
  uploadTitle.value = ''
  uploadCategory.value = '设备手册'
  uploadVisible.value = true
}

function openText() {
  editingId.value = null
  textForm.title = ''
  textForm.category = '设备手册'
  textForm.content = ''
  textVisible.value = true
}

async function openEdit(row: KbDocument) {
  const { data } = await knowledgeApi.get(row.id)
  editingId.value = row.id
  textForm.title = data.title
  textForm.category = data.category
  textForm.content = data.content || ''
  textVisible.value = true
}

async function submitUpload() {
  if (!uploadFile.value?.raw) {
    ElMessage.warning('请选择要上传的文件')
    return
  }
  if (!uploadTitle.value.trim()) {
    ElMessage.warning('请填写文档标题')
    return
  }
  uploading.value = true
  try {
    const data = new FormData()
    data.append('file', uploadFile.value.raw)
    data.append('title', uploadTitle.value)
    data.append('category', uploadCategory.value)
    await knowledgeApi.uploadFile(data)
    ElMessage.success('文档已上传并完成向量化')
    uploadVisible.value = false
    uploadTitle.value = ''
    uploadFile.value = null
    load()
  } finally {
    uploading.value = false
  }
}

async function submitText() {
  if (!textForm.title.trim() || textForm.content.trim().length < 20) {
    ElMessage.warning('请填写标题，正文至少 20 个字符')
    return
  }
  uploading.value = true
  try {
    if (editingId.value) {
      await knowledgeApi.update(editingId.value, { ...textForm })
      ElMessage.success('文档已更新并完成向量化')
    } else {
      await knowledgeApi.uploadText({ ...textForm })
      ElMessage.success('文本已保存并完成向量化')
    }
    textVisible.value = false
    editingId.value = null
    load()
  } finally {
    uploading.value = false
  }
}

async function reindex(row: KbDocument) {
  await knowledgeApi.reindex(row.id)
  ElMessage.success('索引已重建')
  load()
}

async function remove(row: KbDocument) {
  await ElMessageBox.confirm(`确定删除文档「${row.title}」及其索引吗？`, '删除文档', { type: 'warning' })
  await knowledgeApi.remove(row.id)
  ElMessage.success('文档已删除')
  load()
}

async function showDetail(row: KbDocument) {
  const { data } = await knowledgeApi.get(row.id)
  currentDoc.value = data
  drawerVisible.value = true
}

async function runSearch() {
  if (!query.value.trim()) return
  searching.value = true
  try {
    const { data } = await knowledgeApi.search(query.value, 6, mode.value)
    hits.value = data
  } finally {
    searching.value = false
  }
}

function useExample(item: string) {
  query.value = item
  runSearch()
}

onMounted(load)
</script>

<style scoped>
.header-actions {
  display: flex;
  gap: 10px;
}
.knowledge-stats {
  grid-template-columns: repeat(4, 1fr);
}
.tabs-wrap {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 16px 20px;
  border-bottom: 1px solid #f1f5f9;
}
.doc-cell {
  display: flex;
  align-items: center;
  gap: 11px;
}
.doc-icon {
  width: 38px;
  height: 38px;
  border-radius: 11px;
  background: linear-gradient(135deg, #eff6ff, #dbeafe);
  color: #2563eb;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 18px;
}
.doc-cell div:last-child {
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.doc-cell strong {
  font-size: 13px;
  color: #0f172a;
}
.doc-cell span {
  font-size: 10.5px;
  color: #94a3b8;
}
.search-lab {
  padding: 22px;
}
.search-bar {
  display: flex;
  gap: 10px;
}
.mode-select {
  width: 140px;
}
.quick-queries {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-top: 12px;
  font-size: 11.5px;
  color: #94a3b8;
}
.quick-queries button {
  border: 1px solid #e2e8f0;
  background: #f8fafc;
  color: #475569;
  padding: 4px 10px;
  border-radius: 999px;
  font-size: 11px;
  cursor: pointer;
  font-family: inherit;
}
.quick-queries button:hover {
  border-color: #bfdbfe;
  color: #2563eb;
  background: #eff6ff;
}
.hit-list {
  margin-top: 20px;
  display: grid;
  gap: 10px;
}
.hit-item {
  display: flex;
  gap: 13px;
  padding: 14px;
  border: 1px solid #eef2f7;
  border-radius: 13px;
  background: #fcfdff;
}
.hit-rank {
  width: 26px;
  height: 26px;
  border-radius: 8px;
  background: #eff6ff;
  color: #1d4ed8;
  font-weight: 700;
  font-size: 12px;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}
.hit-body {
  min-width: 0;
}
.hit-head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}
.hit-head strong {
  font-size: 13px;
  color: #0f172a;
}
.hit-section {
  font-size: 10.5px;
  color: #2563eb;
  background: #eff6ff;
  padding: 2px 7px;
  border-radius: 5px;
}
.hit-scores {
  margin-left: auto;
  display: flex;
  gap: 8px;
  font-size: 9.5px;
  color: #94a3b8;
}
.hit-body p {
  margin: 7px 0 0;
  color: #64748b;
  font-size: 12px;
  line-height: 1.8;
}
.form-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 0 14px;
}
.doc-summary {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 14px;
  padding: 14px;
  border-radius: 12px;
  background: #f8fafc;
  margin-bottom: 16px;
}
.doc-summary div {
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.doc-summary strong {
  font-size: 14px;
}
.doc-summary span {
  font-size: 11px;
  color: #94a3b8;
}
.chunk-list {
  display: grid;
  gap: 10px;
}
.chunk-item {
  padding: 13px;
  border: 1px solid #eef2f7;
  border-radius: 11px;
}
.chunk-head {
  display: flex;
  align-items: center;
  gap: 8px;
}
.chunk-index {
  font-size: 10px;
  background: #eef2ff;
  color: #4f46e5;
  padding: 2px 6px;
  border-radius: 5px;
}
.chunk-head strong {
  font-size: 12px;
  color: #0f172a;
  flex: 1;
}
.chunk-item p {
  margin: 8px 0 0;
  font-size: 11.5px;
  line-height: 1.85;
  color: #475569;
  white-space: pre-wrap;
}
@media (max-width: 900px) {
  .knowledge-stats {
    grid-template-columns: repeat(2, 1fr);
  }
  .search-bar {
    flex-direction: column;
  }
  .mode-select {
    width: 100%;
  }
}
</style>
