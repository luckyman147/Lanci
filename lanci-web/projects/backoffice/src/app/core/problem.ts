import { HttpErrorResponse } from '@angular/common/http';
import { Problem } from './models';

/** A failure body in the API's envelope carries the problem under `error`; older bodies are the problem itself. */
function unwrap(body: object): object {
  const b = body as { success?: unknown; error?: unknown };
  return b.success === false && b.error && typeof b.error === 'object' ? b.error : body;
}

export function problemOf(error: unknown): Problem {
  if (error instanceof HttpErrorResponse && error.error && typeof error.error === 'object' && !(error.error instanceof Blob)) {
    return { status: error.status, ...(unwrap(error.error) as Problem) };
  }
  return { status: error instanceof HttpErrorResponse ? error.status : undefined };
}

const MESSAGES: Record<string, string> = {
  INVALID_CREDENTIALS: 'The email or password is not right.',
  INVALID_OTP: 'That code is not right. Open your authenticator app and try the new code.',
  USE_BACK_OFFICE: 'This account cannot sign in here.',
  ACCOUNT_SUSPENDED: 'This account is suspended. Ask an administrator.',
  EMAIL_NOT_CONFIRMED: 'Confirm your email address first.',
  CASE_CLAIMED: 'Another reviewer is working on this case.',
  CLAIM_REQUIRED: 'Your claim on this case ended. Claim it again to continue.',
  WRONG_STATE: 'This case was already decided or has changed. Go back to the queue.',
  NOT_FOUND: 'We could not find this. It may have been removed.',
  ESCALATION_DENIED: 'You cannot change your own access.',
  LAST_SUPER_ADMIN: 'The last super-admin cannot be suspended.',
  ROLE_CONFLICT: 'This account is already in that state.',
  OUT_OF_RANGE: 'The value is outside the allowed range.',
  ALREADY_EXISTS: 'This value is already in the list.',
  INVALID_VALUE: 'A value has 2 to 80 characters.',
  FORBIDDEN: 'Your role does not allow this.',
  REAUTH_REQUIRED: 'Sign in again to do this.',
  STORAGE_UNAVAILABLE: 'The file store is not available. Try again in a moment.',
};

/** One sentence that says what happened and what to do next. */
export function messageOf(error: unknown): string {
  const problem = problemOf(error);
  if (problem.code === 'ACCOUNT_LOCKED') {
    return `Too many attempts. Try again in ${Math.max(1, Math.ceil((problem.retryAfterSeconds ?? 900) / 60))} minutes.`;
  }
  if (problem.code === 'VALIDATION_FAILED') {
    const field = problem.errors?.[0]?.field;
    return !field || field === 'reason' || field === 'note' ? 'Choose or write a reason first.'
      : 'Check the form: one of the values is not valid.';
  }
  if (problem.code && MESSAGES[problem.code]) {
    return MESSAGES[problem.code];
  }
  return problem.status === 0 || problem.status === undefined
    ? 'Cannot connect. Check your network and try again.'
    : 'Something went wrong. Try again in a moment.';
}
