import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { CatalogService } from './catalog.service';
import { ContinueWatching } from './models';

describe('CatalogService watch progress', () => {
  let service: CatalogService;
  let backend: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(CatalogService);
    backend = TestBed.inject(HttpTestingController);
  });

  afterEach(() => backend.verify());

  it('posts the player position as a heartbeat', () => {
    service.reportProgress(42, 315).subscribe();

    const req = backend.expectOne('/api/playback/episodes/42/progress');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ positionSeconds: 315 });
    req.flush(null, { status: 202, statusText: 'Accepted' });
  });

  it('loads the continue-watching row with a limit', () => {
    const body: ContinueWatching = { items: [], degraded: true };
    let result: ContinueWatching | undefined;
    service.continueWatching(6).subscribe((r) => (result = r));

    const req = backend.expectOne((r) => r.url === '/api/me/continue-watching');
    expect(req.request.params.get('limit')).toBe('6');
    req.flush(body);
    expect(result).toEqual(body);
  });
});
