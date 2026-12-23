import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { WorkspaceService } from './workspace.service';

describe('WorkspaceService', () => {
  let service: WorkspaceService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(WorkspaceService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => httpMock.verify());

  it('calls the workspace and membership endpoints with the expected methods and bodies', () => {
    service.list().subscribe();
    const list = httpMock.expectOne('/api/v1/workspaces');
    expect(list.request.method).toBe('GET');
    list.flush([]);

    service.create('Field Ops').subscribe();
    const create = httpMock.expectOne('/api/v1/workspaces');
    expect(create.request.method).toBe('POST');
    expect(create.request.body).toEqual({ name: 'Field Ops' });
    create.flush({ id: 'w1', name: 'Field Ops' });

    service.get('w1').subscribe();
    const get = httpMock.expectOne('/api/v1/workspaces/w1');
    expect(get.request.method).toBe('GET');
    get.flush({ id: 'w1', name: 'Field Ops' });

    service.listMembers('w1').subscribe();
    const members = httpMock.expectOne('/api/v1/workspaces/w1/members');
    expect(members.request.method).toBe('GET');
    members.flush([]);

    service.addMember('w1', 'bob@example.com').subscribe();
    const add = httpMock.expectOne('/api/v1/workspaces/w1/members');
    expect(add.request.method).toBe('POST');
    expect(add.request.body).toEqual({ email: 'bob@example.com' });
    add.flush({ userId: 'u2' });

    service.removeMember('w1', 'u2').subscribe();
    const remove = httpMock.expectOne('/api/v1/workspaces/w1/members/u2');
    expect(remove.request.method).toBe('DELETE');
    remove.flush(null, { status: 204, statusText: 'No Content' });
  });
});
