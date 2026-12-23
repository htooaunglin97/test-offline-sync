import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { Member, Workspace } from '../auth/auth.models';

/** HTTP access to workspace and membership endpoints. Authorization is enforced by the server. */
@Injectable({ providedIn: 'root' })
export class WorkspaceService {
  private readonly http = inject(HttpClient);

  list(): Observable<Workspace[]> {
    return this.http.get<Workspace[]>('/api/v1/workspaces');
  }

  create(name: string): Observable<Workspace> {
    return this.http.post<Workspace>('/api/v1/workspaces', { name });
  }

  get(workspaceId: string): Observable<Workspace> {
    return this.http.get<Workspace>(`/api/v1/workspaces/${workspaceId}`);
  }

  listMembers(workspaceId: string): Observable<Member[]> {
    return this.http.get<Member[]>(`/api/v1/workspaces/${workspaceId}/members`);
  }

  addMember(workspaceId: string, email: string): Observable<Member> {
    return this.http.post<Member>(`/api/v1/workspaces/${workspaceId}/members`, { email });
  }

  removeMember(workspaceId: string, userId: string): Observable<void> {
    return this.http.delete<void>(`/api/v1/workspaces/${workspaceId}/members/${userId}`);
  }
}
