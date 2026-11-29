import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { LoginPage } from './login';

describe('LoginPage', () => {
  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({
      imports: [LoginPage],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
  });

  function setup(next?: string) {
    const fixture = TestBed.createComponent(LoginPage);
    if (next) fixture.componentRef.setInput('next', next);
    const router = TestBed.inject(Router);
    const nav = vi.spyOn(router, 'navigateByUrl').mockResolvedValue(true);
    return { page: fixture.componentInstance, backend: TestBed.inject(HttpTestingController), nav };
  }

  function loginAs(role: 'ADMIN' | 'VIEWER') {
    return { token: 't', expiresAt: new Date(Date.now() + 60_000).toISOString(), user: { id: 1, email: 'a@b.test', displayName: 'A', role } };
  }

  it('does not call the API when the form is invalid', () => {
    const { page, backend } = setup();
    page.form.setValue({ displayName: '', email: 'bad', password: 'short' });
    page.submit();
    backend.expectNone('/api/auth/login');
  });

  it('sends staff to the dashboard after login', () => {
    const { page, backend, nav } = setup();
    page.form.patchValue({ email: 'admin@reeldesk.test', password: 'admin12345' });
    page.submit();
    backend.expectOne('/api/auth/login').flush(loginAs('ADMIN'));
    expect(nav).toHaveBeenCalledWith('/admin');
  });

  it('ignores an off-site ?next= to prevent open redirects', () => {
    const { page, backend, nav } = setup('//evil.example.com');
    page.form.patchValue({ email: 'v@reeldesk.test', password: 'viewer-pass' });
    page.submit();
    backend.expectOne('/api/auth/login').flush(loginAs('VIEWER'));
    expect(nav).toHaveBeenCalledWith('/');
  });

  it('shows the API error message on bad credentials', () => {
    const { page, backend } = setup();
    page.form.patchValue({ email: 'v@reeldesk.test', password: 'wrong-pass' });
    page.submit();
    backend.expectOne('/api/auth/login').flush({ detail: 'Invalid email or password' }, { status: 401, statusText: 'Unauthorized' });
    expect(page.error()).toBe('Invalid email or password');
    expect(page.busy()).toBe(false);
  });
});
