import { HttpErrorResponse } from '@angular/common/http';
import { describeError } from './api-error';

describe('describeError', () => {
  it('lists business-rule violations from problem+json', () => {
    const err = new HttpErrorResponse({
      status: 422,
      error: { detail: 'Title cannot be published yet', violations: ['posterUrl is required', 'category is required'] },
    });
    expect(describeError(err)).toBe('Title cannot be published yet: posterUrl is required, category is required');
  });

  it('joins field validation errors', () => {
    const err = new HttpErrorResponse({ status: 400, error: { detail: 'Validation failed', fields: { email: 'must be a well-formed email address' } } });
    expect(describeError(err)).toBe('email must be a well-formed email address');
  });

  it('explains network failures', () => {
    expect(describeError(new HttpErrorResponse({ status: 0 }))).toContain('Cannot reach the server');
  });

  it('falls back for non-HTTP errors', () => {
    expect(describeError(new Error('boom'))).toBe('Something went wrong. Please try again.');
  });
});
