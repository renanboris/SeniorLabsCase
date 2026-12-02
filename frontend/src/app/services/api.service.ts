import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import {
  AiJob,
  AiStatus,
  Discipline,
  DisciplineRequest,
  ExtractedTextResponse,
  KnowledgeGraph,
  Lesson,
  LessonRequest,
  PagedResponse,
  SearchParams,
  Summary,
  SummaryUpdateRequest,
  SummaryUpsertRequest,
  TagStat
} from '../models/study.models';

@Injectable({ providedIn: 'root' })
export class ApiService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = '/api/v1';

  // --- Disciplinas ---
  listDisciplines(): Observable<Discipline[]> {
    return this.http.get<Discipline[]>(`${this.baseUrl}/disciplines`);
  }

  createDiscipline(req: DisciplineRequest): Observable<Discipline> {
    return this.http.post<Discipline>(`${this.baseUrl}/disciplines`, req);
  }

  updateDiscipline(id: string, req: DisciplineRequest): Observable<Discipline> {
    return this.http.put<Discipline>(`${this.baseUrl}/disciplines/${id}`, req);
  }

  deleteDiscipline(id: string): Observable<void> {
    return this.http.delete<void>(`${this.baseUrl}/disciplines/${id}`);
  }

  // --- Aulas ---
  listLessons(disciplineId?: string): Observable<Lesson[]> {
    let params = new HttpParams();
    if (disciplineId) {
      params = params.set('disciplineId', disciplineId);
    }
    return this.http.get<Lesson[]>(`${this.baseUrl}/lessons`, { params });
  }

  createLesson(req: LessonRequest): Observable<Lesson> {
    return this.http.post<Lesson>(`${this.baseUrl}/lessons`, req);
  }

  updateLesson(id: string, req: LessonRequest): Observable<Lesson> {
    return this.http.put<Lesson>(`${this.baseUrl}/lessons/${id}`, req);
  }

  deleteLesson(id: string): Observable<void> {
    return this.http.delete<void>(`${this.baseUrl}/lessons/${id}`);
  }

  // --- Resumos & Busca Full-Text ---
  searchSummaries(search: SearchParams): Observable<PagedResponse<Summary>> {
    let params = new HttpParams()
      .set('sortBy', search.sortBy)
      .set('sortDir', search.sortDir)
      .set('page', String(search.page ?? 0))
      .set('size', String(search.size ?? 24));

    if (search.q?.trim()) {
      params = params.set('q', search.q.trim());
    }
    if (search.disciplineId) {
      params = params.set('disciplineId', search.disciplineId);
    }
    if (search.lessonId) {
      params = params.set('lessonId', search.lessonId);
    }
    if (search.tags?.length) {
      for (const tag of search.tags) {
        params = params.append('tags', tag);
      }
    }
    return this.http.get<PagedResponse<Summary>>(`${this.baseUrl}/summaries`, { params });
  }

  getSummary(id: string): Observable<Summary> {
    return this.http.get<Summary>(`${this.baseUrl}/summaries/${id}`);
  }

  createSummary(req: SummaryUpsertRequest): Observable<Summary> {
    return this.http.post<Summary>(`${this.baseUrl}/summaries`, req);
  }

  updateSummary(id: string, req: SummaryUpdateRequest): Observable<Summary> {
    return this.http.put<Summary>(`${this.baseUrl}/summaries/${id}`, req);
  }

  deleteSummary(id: string): Observable<void> {
    return this.http.delete<void>(`${this.baseUrl}/summaries/${id}`);
  }

  listTags(): Observable<TagStat[]> {
    return this.http.get<TagStat[]>(`${this.baseUrl}/tags`);
  }

  // --- Extracao de Arquivos (PDF, DOCX, TXT) ---
  extractFileText(file: File): Observable<ExtractedTextResponse> {
    const formData = new FormData();
    formData.append('file', file);
    return this.http.post<ExtractedTextResponse>(`${this.baseUrl}/files/extract`, formData);
  }

  // --- Assistente Inteligente (IA Senior X via Backend) ---
  getAiStatus(): Observable<AiStatus> {
    return this.http.get<AiStatus>(`${this.baseUrl}/ai/status`);
  }

  startSummarizeTextJob(payload: {
    lessonId?: string | null;
    disciplineName?: string;
    lessonTitle?: string;
    sourceFilename?: string;
    text: string;
    depth: string;
  }): Observable<AiJob> {
    return this.http.post<AiJob>(`${this.baseUrl}/ai/jobs/summarize-text`, payload);
  }

  startGenerateTopicJob(payload: {
    lessonId?: string | null;
    disciplineName?: string;
    lessonTitle?: string;
    topic: string;
    depth: string;
  }): Observable<AiJob> {
    return this.http.post<AiJob>(`${this.baseUrl}/ai/jobs/generate-topic`, payload);
  }

  getAiJob(jobId: string): Observable<AiJob> {
    return this.http.get<AiJob>(`${this.baseUrl}/ai/jobs/${jobId}`);
  }

  cancelAiJob(jobId: string): Observable<AiJob> {
    return this.http.post<AiJob>(`${this.baseUrl}/ai/jobs/${jobId}/cancel`, {});
  }

  // --- Grafo de Conhecimento ---
  getKnowledgeGraph(disciplineId?: string | null): Observable<KnowledgeGraph> {
    let params = new HttpParams();
    if (disciplineId) {
      params = params.set('disciplineId', disciplineId);
    }
    return this.http.get<KnowledgeGraph>(`${this.baseUrl}/graph`, { params });
  }
}
