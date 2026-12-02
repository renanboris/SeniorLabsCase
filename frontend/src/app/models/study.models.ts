export interface Discipline {
  id: string;
  name: string;
  description: string | null;
  colorHex: string;
  lessonCount: number;
  summaryCount: number;
  createdAt: string;
  updatedAt: string;
}

export interface DisciplineRequest {
  name: string;
  description?: string | null;
  colorHex?: string | null;
}

export interface Lesson {
  id: string;
  disciplineId: string;
  disciplineName: string;
  disciplineColorHex: string;
  title: string;
  lessonOrder: number;
  lessonDate: string | null;
  hasSummary: boolean;
  summaryId: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface LessonRequest {
  disciplineId: string;
  title: string;
  lessonOrder?: number | null;
  lessonDate?: string | null;
}

export interface ConceptRelation {
  source: string;
  target: string;
  label: string;
}

export interface Summary {
  id: string;
  lessonId: string;
  lessonTitle: string;
  disciplineId: string;
  disciplineName: string;
  disciplineColorHex: string;
  title: string;
  content: string;
  snippet: string;
  tags: string[];
  sourceType: 'MANUAL' | 'FILE_AI' | 'TOPIC_AI';
  sourceFilename: string | null;
  wordCount: number;
  charCount: number;
  readingMinutes: number;
  promptTokens: number | null;
  replyTokens: number | null;
  aiModel: string | null;
  relevanceScore: number | null;
  createdAt: string;
  updatedAt: string;
}

export interface SummaryUpsertRequest {
  lessonId: string;
  title: string;
  content: string;
  tags: string[];
  sourceType: 'MANUAL' | 'FILE_AI' | 'TOPIC_AI';
  sourceFilename?: string | null;
  promptTokens?: number | null;
  replyTokens?: number | null;
  aiModel?: string | null;
  overwriteExisting: boolean;
  concepts?: string[];
  relations?: ConceptRelation[];
}

export interface SummaryUpdateRequest {
  title: string;
  content: string;
  tags: string[];
  sourceType?: 'MANUAL' | 'FILE_AI' | 'TOPIC_AI';
  sourceFilename?: string | null;
  promptTokens?: number | null;
  replyTokens?: number | null;
  aiModel?: string | null;
  concepts?: string[];
  relations?: ConceptRelation[];
}

export interface PagedResponse<T> {
  items: T[];
  totalItems: number;
  page: number;
  size: number;
  totalPages: number;
}

export interface TagStat {
  id: string;
  name: string;
  summaryCount: number;
}

export interface ExtractedTextResponse {
  filename: string;
  detectedMimeType: string;
  text: string;
  charCount: number;
  wordCount: number;
  estimatedPages: number;
  estimatedTokens: number;
  recommendedStrategy: 'SINGLE_SHOT' | 'MAP_REDUCE_PARALLEL';
}

export interface AiJob {
  id: string;
  lessonId: string | null;
  mode: 'FILE_SUMMARY' | 'TOPIC_GENERATION';
  status: 'PENDING' | 'PROCESSING' | 'COMPLETED' | 'FAILED' | 'CANCELLED';
  progressPct: number;
  stageLabel: string;
  strategy: string | null;
  suggestedTitle: string | null;
  resultMarkdown: string | null;
  suggestedTags: string[];
  extractedConcepts: string[];
  extractedRelations: ConceptRelation[];
  promptTokens: number;
  replyTokens: number;
  latencyMs: number;
  aiModel: string | null;
  errorMessage: string | null;
  createdAt: string;
  completedAt: string | null;
}

export interface AiStatus {
  mode: string;
  provider: string;
  model: string;
  seniorCredentialsConfigured: boolean;
  rateLimitCapacity: number;
  rateLimitRefillMinutes: number;
}

export interface GraphNode {
  id: string;
  entityId: string;
  label: string;
  type: 'DISCIPLINE' | 'SUMMARY' | 'CONCEPT';
  colorHex: string;
  subtitle: string;
  degree: number;
}

export interface GraphEdge {
  id: string;
  source: string;
  target: string;
  label: string;
  type: 'HIERARCHY' | 'COVERS' | 'SEMANTIC';
}

export interface KnowledgeGraph {
  nodes: GraphNode[];
  edges: GraphEdge[];
  stats: {
    disciplineCount: number;
    summaryCount: number;
    conceptCount: number;
    edgeCount: number;
  };
}

export interface SearchParams {
  q?: string;
  disciplineId?: string | null;
  lessonId?: string | null;
  tags?: string[];
  sortBy: 'date' | 'relevance' | 'size';
  sortDir: 'asc' | 'desc';
  page?: number;
  size?: number;
}
