import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { authInterceptor } from './auth.interceptor';
import { AuthService } from './auth.service';
import { AuthResponse } from './models';

function response(role: AuthResponse['user']['role'], expiresInMs = 3_600_000): AuthResponse {
  return {
    token: 'jwt-token',
    expiresAt: new Date(Date.now() + expiresInMs).toISOString(),
    user: { id: 1, email: 'a@b.test', displayName: 'A', role },
  };
}

describe('AuthService + authInterceptor', () => {
  let http: HttpClient;
  let backend: HttpTestingController;
  let auth: AuthService;

  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpClient);
    backend = TestBed.inject(HttpTestingController);
    auth = TestBed.inject(AuthService);
  });

  afterEach(() => backend.verify());

  function signIn(role: AuthResponse['user']['role'] = 'EDITOR', expiresInMs?: number) {
    auth.login('a@b.test', 'password1').subscribe();
    backend.expectOne('/api/auth/login').flush(response(role, expiresInMs));
  }

  it('stores the session and derives roles', () => {
    signIn('EDITOR');
    expect(auth.isLoggedIn()).toBe(true);
    expect(auth.isStaff()).toBe(true);
    expect(auth.isAdmin()).toBe(false);
    expect(JSON.parse(localStorage.getItem('reeldesk.session')!).token).toBe('jwt-token');
  });

  it('attaches the bearer token to API calls only', () => {
    signIn();
    http.get('/api/admin/dashboard').subscribe();
    expect(backend.expectOne('/api/admin/dashboard').request.headers.get('Authorization')).toBe('Bearer jwt-token');

    http.get('https://cdn.example.com/master.m3u8', { responseType: 'text' }).subscribe();
    expect(backend.expectOne('https://cdn.example.com/master.m3u8').request.headers.has('Authorization')).toBe(false);
  });

  it('drops an expired token instead of sending it', () => {
    signIn('VIEWER', -1000);
    expect(auth.token()).toBeNull();
    http.get('/api/me').subscribe({ error: () => undefined });
    expect(backend.expectOne('/api/me').request.headers.has('Authorization')).toBe(false);
  });

  it('logs out and redirects to login when the API answers 401', () => {
    const router = TestBed.inject(Router);
    const navigate = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    signIn();

    http.get('/api/me').subscribe({ error: () => undefined });
    backend.expectOne('/api/me').flush({ detail: 'Authentication required' }, { status: 401, statusText: 'Unauthorized' });

    expect(auth.isLoggedIn()).toBe(false);
    expect(navigate).toHaveBeenCalledWith(['/login'], { queryParams: { expired: 1 } });
  });
});
