import { HttpErrorResponse } from '@angular/common/http';
import { I18n } from '../i18n/i18n';
import { Problem } from './models';

/** What to show for a failed call: one message for the form, and messages per field. */
export interface Described {
  message: string;
  fields: Record<string, string>;
  code?: string;
}

/** A failure body in the API's envelope carries the problem under `error`; older bodies are the problem itself. */
function unwrap(body: object): object {
  const b = body as { success?: unknown; error?: unknown };
  return b.success === false && b.error && typeof b.error === 'object' ? b.error : body;
}

export function problemOf(error: unknown): Problem {
  if (error instanceof HttpErrorResponse && error.error && typeof error.error === 'object') {
    return { status: error.status, ...(unwrap(error.error) as Problem) };
  }
  return { status: error instanceof HttpErrorResponse ? error.status : undefined };
}

/** Maps an API error to a message that says what to do next, in the current language. */
export function describe(error: unknown, i18n: I18n): Described {
  const problem = problemOf(error);
  const t = i18n.t;
  const fields: Record<string, string> = {};
  let message: string;
  switch (problem.code) {
    case 'INVALID_CREDENTIALS':
      message = t('err_invalid_credentials');
      if (problem.attemptsLeft !== undefined) {
        message += ' ' + t('err_attempts', { n: problem.attemptsLeft });
      }
      break;
    case 'ACCOUNT_LOCKED':
      message = t('err_locked', { m: Math.max(1, Math.ceil((problem.retryAfterSeconds ?? 900) / 60)) });
      break;
    case 'EMAIL_NOT_CONFIRMED': message = t('err_unconfirmed'); break;
    case 'USE_BACK_OFFICE': message = t('err_use_backoffice'); break;
    case 'ACCOUNT_SUSPENDED': message = t('err_suspended'); break;
    case 'EMAIL_ALREADY_USED':
      message = t('err_email_used');
      fields['email'] = t('err_email_used');
      break;
    case 'WEAK_PASSWORD':
      message = t('err_weak_password');
      fields['password'] = t('err_weak_password');
      break;
    case 'TERMS_NOT_ACCEPTED': message = t('err_terms'); break;
    case 'INVALID_OTP': message = t('err_invalid_otp'); break;
    case 'TOKEN_EXPIRED': message = t('err_token_expired'); break;
    case 'TOKEN_INVALID': message = t('err_token_invalid'); break;
    case 'VALIDATION_FAILED':
    case 'FILE_REJECTED':
      for (const e of problem.errors ?? []) {
        const key = 'vf_' + e.code;
        fields[e.field] = i18n.has(key) ? t(key) : t('err_generic');
      }
      message = Object.values(fields)[0] ?? t('err_generic');
      break;
    case 'CONSENT_REQUIRED': message = t('vf_CONSENT_REQUIRED'); break;
    case 'WRONG_STATE': message = t('err_wrong_state'); break;
    case 'STUDENT_NOT_VERIFIED': message = t('err_not_verified'); break;
    case 'COMPANY_NOT_VERIFIED': message = t('err_company_not_verified'); break;
    case 'ALREADY_APPLIED': message = t('err_already_applied'); break;
    case 'OPPORTUNITY_CLOSED': message = t('err_opp_closed'); break;
    case 'IDENTITY_UNAVAILABLE': message = t('err_identity'); break;
    case 'COMPANY_REQUIRED': message = t('err_company_required'); break;
    case 'STORAGE_UNAVAILABLE': message = t('err_storage'); break;
    case 'MESSAGE_REFUSED': {
      const key = 'ai_refused_' + problem.reason;
      message = i18n.has(key) ? t(key) : t('err_generic');
      break;
    }
    case 'DAILY_LIMIT_REACHED': message = t('ai_limit', { n: problem.limit ?? 30 }); break;
    case 'MODEL_UNAVAILABLE': message = t('ai_down'); break;
    case 'RATE_LIMITED': message = t('err_rate_limited', { n: problem.retryAfterSeconds ?? 30 }); break;
    default:
      if (problem.status === 429) { // the gateway's own refusal has no JSON body
        message = t('err_rate_limited', { n: 30 });
      } else {
        message = problem.status === undefined || problem.status === 0 ? t('err_network') : t('err_generic');
      }
  }
  return { message, fields, code: problem.code };
}
