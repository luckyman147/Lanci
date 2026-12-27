/** Shapes of the identity-service API used by the back office. */
export interface UserView {
  id: string;
  email: string;
  roles: string[];
  permissions: string[];
  status: string;
  mfa: boolean;
  profile: { firstName: string; lastName: string; displayName: string; locale: string };
}

export interface SessionResponse {
  accessToken: string;
  expiresIn: number;
  user?: UserView;
}

export interface Problem {
  code?: string;
  status?: number;
  detail?: string;
  errors?: { field: string; code: string; message: string }[];
  retryAfterSeconds?: number;
  attemptsLeft?: number;
  enrolmentToken?: string;
}

export type DocKind = 'STUDENT_CARD' | 'CIN_FRONT' | 'CIN_BACK';
export type QueueTab = 'PENDING' | 'ESCALATED' | 'DECIDED_TODAY';
export type RejectReason =
  'UNREADABLE' | 'EXPIRED_CARD' | 'NAME_MISMATCH' | 'MISSING_DOCUMENT' | 'SUSPECTED_FRAUD' | 'OTHER';

export interface QueueRow {
  caseId: string;
  studentName: string;
  school: string;
  submittedAt: string;
  escalated: boolean;
  claimedBy?: string;
  claimedUntil?: string;
}

export interface QueuePage {
  items: QueueRow[];
  counts: { pending: number; escalated: number; decidedToday: number };
}

export interface CaseDetails {
  fullName: string;
  cin: string;
  birthDate: string;
  phone: string;
  school: string;
  fieldOfStudy: string;
  studentNumber: string;
  academicYear: string;
  cardExpiry: string;
}

export interface CaseView {
  id: string;
  status: string;
  attempt: number;
  escalated: boolean;
  submittedAt?: string;
  details?: CaseDetails;
  documents: { kind: DocKind; fileName: string; contentType: string; sizeBytes: number; ocr?: { status: 'READ' | 'NOT_READ'; nameFound?: boolean; cinFound?: boolean } }[];
  checks: { code: string; passed: boolean }[];
  claim?: { reviewerId: string; reviewerName: string; until: string };
}

// ---- back office: users, activity log, settings, reports, counters ---------------------------------------------

export interface AdminUserRow {
  id: string;
  email: string;
  name: string;
  status: string;
  roles: string[];
  createdAt: string;
}

export interface AdminUserPage {
  items: AdminUserRow[];
  total: number;
  page: number;
  size: number;
}

export interface AdminUserDetail {
  id: string;
  email: string;
  firstName: string;
  lastName: string;
  displayName: string;
  locale: string;
  status: string;
  roles: string[];
  createdAt: string;
  emailVerifiedAt?: string;
  lastSignInAt?: string;
  /** Student verification status when the person is a student. */
  verification?: string;
}

export interface DayCount {
  day: string;
  count: number;
}

export interface IdentityStats {
  users: number;
  usersByRole: Record<string, number>;
  usersByStatus: Record<string, number>;
  newUsersPerDay: DayCount[];
  pendingVerifications: number;
  escalatedVerifications: number;
  decidedToday: number;
}

export interface MarketStats {
  opportunitiesByStatus: Record<string, number>;
  opportunitiesByModeration: Record<string, number>;
  applicationsByStatus: Record<string, number>;
  companies: number;
  suspendedCompanies: number;
  jobsCompleted: number;
  averageRating: number;
  reviews: number;
  openReports: number;
  applicationsPerDay: DayCount[];
}

export interface AiStats {
  conversations: { total: number; byPurpose: Record<string, number> };
  messages: { total: number; estimatedTokens: number; perDay: DayCount[] };
  today: { day: string; activeUsers: number; messages: number; usersAtLimit: number };
  dailyLimit: number;
  provider?: string;
  model?: string;
}

export interface AuditEntry {
  id: string;
  actorId?: string;
  actorName?: string;
  action: string;
  targetType: string;
  targetId?: string;
  reason?: string;
  detail: Record<string, unknown>;
  at: string;
}

export interface AuditPage {
  items: AuditEntry[];
  total: number;
  page: number;
  size: number;
}

export interface AuditFilters {
  action?: string;
  target?: string;
  from?: string;
  to?: string;
  page?: number;
}

export interface Setting {
  key: string;
  value: number;
  defaultValue: number;
  min: number;
  max: number;
  description: string;
  updatedAt?: string;
  updatedBy?: string;
}

export interface ListItem {
  id: string;
  value: string;
  active: boolean;
  sortOrder: number;
}

export type ListName = 'schools' | 'fields';

export interface ReportRow {
  opportunityId: string;
  title: string;
  companyName: string;
  moderation: string;
  openReports: number;
  totalReports: number;
  lastReportAt: string;
  reasons: string[];
}

export interface ReportPage {
  items: ReportRow[];
  total: number;
  page: number;
  size: number;
}

export interface ReportDetail {
  opportunityId: string;
  title: string;
  description: string;
  type: string;
  mode: string;
  city: string;
  budgetMin?: number;
  budgetMax?: number;
  status: string;
  moderation: string;
  moderationReason?: string;
  companyName: string;
  companySector: string;
  reports: { reason: string; details: string; status: string; createdAt: string }[];
}

export type ReportAction = 'dismiss' | 'hide' | 'remove' | 'restore';
