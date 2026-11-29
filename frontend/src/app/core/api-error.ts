import { HttpErrorResponse } from '@angular/common/http';

/** Turns the API's RFC 7807 problem+json into a message a person can act on. */
export function describeError(err: unknown): string {
  if (!(err instanceof HttpErrorResponse)) {
    return 'Something went wrong. Please try again.';
  }
  if (err.status === 0) {
    return 'Cannot reach the server. Check your connection.';
  }
  const body = err.error ?? {};
  const violations: string[] | undefined = body.violations;
  if (Array.isArray(violations) && violations.length) {
    return `${body.detail}: ${violations.join(', ')}`;
  }
  const fields: Record<string, string> | undefined = body.fields;
  if (fields && Object.keys(fields).length) {
    return Object.entries(fields)
      .map(([field, msg]) => `${field} ${msg}`)
      .join('; ');
  }
  return body.detail ?? `Request failed (${err.status})`;
}
