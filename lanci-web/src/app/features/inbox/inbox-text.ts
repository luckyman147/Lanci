import { InboxItem } from '../../core/api/models';
import { Dictionary } from '../../core/i18n/fr';

/** Ids in a link are only ever letters, digits and dashes: anything else never reaches an address. */
const SAFE_ID = /^[\w-]+$/;

/** The sentence of an entry: its dictionary key and the values to put in it. */
export function inboxSentence(item: InboxItem): { key: keyof Dictionary; params: Record<string, string | number> } {
  const p = item.params ?? {};
  const count = Number(p['count'] ?? 1);
  const params = { title: p['opportunityTitle'] ?? p['legalName'] ?? '', name: p['applicantName'] ?? p['businessName'] ?? p['senderName'] ?? p['actorName'] ?? '', n: count };
  const many = item.type === 'CHAT_MESSAGE' && count > 1;
  return { key: `inbox_${item.type}${many ? '_MANY' : ''}` as keyof Dictionary, params };
}

/** Where an entry leads. Built here from the kind and the ids, so no address is ever stored or trusted. */
export function inboxLink(item: InboxItem): string {
  const p = item.params ?? {};
  const safe = (v: string | number | undefined) => (typeof v === 'string' && SAFE_ID.test(v) ? v : null);
  switch (item.type) {
    case 'APPLICATION_RECEIVED': {
      const id = safe(p['opportunityId']);
      return id ? `/app/opportunities/${id}/applicants` : '/app/opportunities';
    }
    case 'APPLICATION_ACCEPTED':
    case 'CHAT_MESSAGE':
    case 'JOB_DELIVERED':
    case 'JOB_CHANGES_REQUESTED':
    case 'JOB_COMPLETED': {
      const id = safe(p['applicationId']);
      return id ? `/app/chat/${id}` : '/app/chat';
    }
    case 'VERIFICATION_APPROVED':
    case 'VERIFICATION_REJECTED':
      return '/app/verification';
    case 'COMPANY_VERIFICATION_APPROVED':
    case 'COMPANY_VERIFICATION_REJECTED':
      return '/app/company/verification';
    default:
      return '/app/opportunities';
  }
}
