import { Component, inject, input, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { describeError } from '../core/api-error';
import { AuthService } from '../core/auth.service';

@Component({
  selector: 'app-login',
  imports: [ReactiveFormsModule],
  template: `
    <div class="mx-auto" style="max-width: 420px">
      <h1 class="h3 mb-3">{{ mode() === 'login' ? 'Sign in' : 'Create account' }}</h1>
      @if (expired()) {
        <div class="alert alert-info">Your session expired. Please sign in again.</div>
      }
      @if (error()) {
        <div class="alert alert-danger" role="alert">{{ error() }}</div>
      }
      <form [formGroup]="form" (ngSubmit)="submit()" novalidate>
        @if (mode() === 'register') {
          <div class="mb-3">
            <label class="form-label" for="displayName">Name</label>
            <input id="displayName" class="form-control" formControlName="displayName" />
          </div>
        }
        <div class="mb-3">
          <label class="form-label" for="email">Email</label>
          <input id="email" type="email" class="form-control" formControlName="email"
                 [class.is-invalid]="form.controls.email.touched && form.controls.email.invalid" />
          <div class="invalid-feedback">Enter a valid email.</div>
        </div>
        <div class="mb-3">
          <label class="form-label" for="password">Password</label>
          <input id="password" type="password" class="form-control" formControlName="password"
                 [class.is-invalid]="form.controls.password.touched && form.controls.password.invalid" />
          <div class="invalid-feedback">At least 8 characters.</div>
        </div>
        <button class="btn btn-primary w-100" type="submit" [disabled]="busy()">
          {{ busy() ? 'Please wait…' : mode() === 'login' ? 'Sign in' : 'Create account' }}
        </button>
      </form>
      <button class="btn btn-link px-0 mt-2" type="button" (click)="toggle()">
        {{ mode() === 'login' ? 'New here? Create an account' : 'Have an account? Sign in' }}
      </button>
    </div>
  `,
})
export class LoginPage {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly fb = inject(FormBuilder);

  readonly next = input<string>();
  readonly expired = input<string>();

  readonly mode = signal<'login' | 'register'>('login');
  readonly busy = signal(false);
  readonly error = signal<string | null>(null);

  readonly form = this.fb.nonNullable.group({
    displayName: [''],
    email: ['', [Validators.required, Validators.email]],
    password: ['', [Validators.required, Validators.minLength(8)]],
  });

  toggle(): void {
    this.mode.update((m) => (m === 'login' ? 'register' : 'login'));
    this.error.set(null);
  }

  submit(): void {
    this.form.markAllAsTouched();
    const { email, password, displayName } = this.form.getRawValue();
    if (this.form.invalid || (this.mode() === 'register' && !displayName.trim())) {
      this.error.set(this.mode() === 'register' && !displayName.trim() ? 'Enter your name.' : null);
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    const call =
      this.mode() === 'login' ? this.auth.login(email, password) : this.auth.register(email, password, displayName);
    call.subscribe({
      next: (res) => {
        this.busy.set(false);
        const fallback = res.user.role === 'VIEWER' ? '/' : '/admin';
        this.router.navigateByUrl(this.safeNext() ?? fallback);
      },
      error: (err) => {
        this.busy.set(false);
        this.error.set(describeError(err));
      },
    });
  }

  /** Only follow in-app paths, never an absolute URL from the query string (open-redirect guard). */
  private safeNext(): string | null {
    const n = this.next();
    return n && n.startsWith('/') && !n.startsWith('//') ? n : null;
  }
}
