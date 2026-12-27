/** Shapes of the identity-service API (see /api/v1 in the backend OpenAPI). */
export type Role = 'STUDENT' | 'BUSINESS' | 'REVIEWER' | 'SUPPORT' | 'ADMIN' | 'SUPER_ADMIN';
export type SelfServiceRole = 'STUDENT' | 'BUSINESS';

export interface ProfileView {
  firstName: string;
  lastName: string;
  displayName: string;
  locale: string;
  /** The picture, when the person set one (a public address). */
  avatarUrl?: string;
}

export interface UserView {
  id: string;
  email: string;
  roles: Role[];
  permissions: string[];
  status: string;
  mfa: boolean;
  profile: ProfileView;
}

/** One entry of the bell: the kind of event and its values; the web app writes the sentence. */
export interface InboxItem {
  id: string;
  type: string;
  params: Record<string, string | number>;
  createdAt: string;
  read: boolean;
}

export interface InboxView {
  unread: number;
  items: InboxItem[];
}

export type LinkKind = 'PORTFOLIO' | 'VIDEO' | 'PROJECT' | 'OTHER';

/** A link a student put on their profile. */
export interface ProfileLink {
  id: string;
  kind: LinkKind;
  label: string | null;
  url: string;
}

export type NotificationCategory = 'VERIFICATION' | 'APPLICATIONS' | 'MESSAGES' | 'JOBS' | 'MODERATION';

export interface NotificationsView {
  categories: { category: NotificationCategory; enabled: boolean }[];
}

export interface PrivacyView {
  termsVersion: string | null;
  termsAcceptedAt: string | null;
  memberSince: string;
  emailVerifiedAt: string | null;
  secondFactorEnabled: boolean;
}

export type SecondFactorMethod = 'TOTP' | 'EMAIL';

/** Account settings: is the second sign-in step on, which method is offered first, which can be chosen. */
export interface SecondFactorView {
  enabled: boolean;
  method: SecondFactorMethod | null;
  totpConfigured: boolean;
  methods: SecondFactorMethod[];
}

/** What the authenticator app needs: the otpauth:// address (drawn as a QR code) and the same secret as text. */
export interface TotpSetup {
  otpauthUri: string;
  secret: string;
}

export interface EmailCodeSent {
  resendAfterSeconds: number;
  expiresInSeconds: number;
}

export interface SessionResponse {
  accessToken: string;
  tokenType: string;
  expiresIn: number;
  user?: UserView;
}

export interface RegisterRequest {
  firstName: string;
  lastName: string;
  email: string;
  password: string;
  role: SelfServiceRole;
  locale: string;
  termsVersion: string;
  termsAccepted: boolean;
}

/** application/problem+json, with the extra fields the API adds for some codes. */
export interface Problem {
  code?: string;
  title?: string;
  status?: number;
  detail?: string;
  errors?: { field: string; code: string; message: string }[];
  attemptsLeft?: number;
  retryAfterSeconds?: number;
  /** Sent with MFA_REQUIRED when the person turned the second sign-in step on. */
  challengeToken?: string;
  /** Sent with MFA_ENROLMENT_REQUIRED: the short token that opens the authenticator setup of a team member. */
  enrolmentToken?: string;
  methods?: SecondFactorMethod[];
  preferredMethod?: SecondFactorMethod;
  /** Why the assistant refused a message, and the daily limit it applies. */
  reason?: string;
  limit?: number;
}

export type VerificationStatus = 'NOT_STARTED' | 'DRAFT' | 'PENDING' | 'APPROVED' | 'REJECTED' | 'EXPIRED';
export type DocKind = 'STUDENT_CARD' | 'CIN_FRONT' | 'CIN_BACK';
export type RejectReason =
  'UNREADABLE' | 'EXPIRED_CARD' | 'NAME_MISMATCH' | 'MISSING_DOCUMENT' | 'SUSPECTED_FRAUD' | 'OTHER';

/** The nine fields of the verification form; dates are ISO (yyyy-mm-dd). */
export interface VerificationDetails {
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

export interface VerificationDocument {
  kind: DocKind;
  fileName: string;
  contentType: string;
  sizeBytes: number;
  uploadedAt: string;
  /** What reading the photo found; absent for files that are not read (the back of the card, PDFs). */
  ocr?: { status: 'READ' | 'NOT_READ'; nameFound?: boolean; cinFound?: boolean };
}

/** What GET /verification/me returns; empty values are left out by the API. */
export interface VerificationState {
  status: VerificationStatus;
  attempt: number;
  attemptsBeforeSeniorReview: number;
  currentPrivacyVersion: string;
  details?: VerificationDetails;
  documents: VerificationDocument[];
  consent?: { version: string; acceptedAt: string };
  submittedAt?: string;
  decision?: { reasonCode?: RejectReason; note?: string; decidedAt: string };
  validUntil?: string;
}

export type MarketType = 'LOGO' | 'SOCIAL' | 'WEB' | 'PHOTO' | 'PRINT' | 'VIDEO';
export type MarketMode = 'REMOTE' | 'ONSITE' | 'HYBRID';
export type OpportunityStatus = 'ACTIVE' | 'PAUSED' | 'CLOSED';
export type ApplicationStatus = 'SENT' | 'SEEN' | 'SHORTLISTED' | 'ACCEPTED' | 'DECLINED' | 'DELIVERED' | 'COMPLETED';

/** What the student handed over, and the business's last request for changes. */
export interface JobDelivery {
  note: string;
  link: string;
  deliveredAt: string;
  changesNote?: string;
  changesAt?: string;
}

export interface ReviewView {
  stars: number;
  comment: string;
  createdAt: string;
}

/** The job after the acceptance, as the signed-in person of either side sees it. */
export interface JobView {
  applicationId: string;
  status: ApplicationStatus;
  opportunityTitle: string;
  studentName: string;
  businessName: string;
  iAmStudent: boolean;
  delivery?: JobDelivery;
  myReview?: ReviewView;
  /** Only present once I have reviewed too, or when it is old enough to be public. */
  theirReview?: ReviewView;
}

export interface PublicReview {
  stars: number;
  comment: string;
  authorName: string;
  authorRole: 'STUDENT' | 'BUSINESS';
  opportunityTitle: string;
  createdAt: string;
}

export interface Reviews {
  average: number;
  count: number;
  items: PublicReview[];
}

export interface Page<T> {
  items: T[];
  total: number;
  page: number;
  size: number;
}

/** An opportunity as the marketplace returns it. `applicants` is only there for its owner. */
export interface Opportunity {
  id: string;
  title: string;
  description: string;
  type: MarketType;
  mode: MarketMode;
  city: string;
  budgetMin?: number;
  budgetMax?: number;
  deadline: string;
  status: OpportunityStatus;
  /** VISIBLE, or HIDDEN / REMOVED when staff decided so (the business sees it on its own list). */
  moderation?: 'VISIBLE' | 'HIDDEN' | 'REMOVED';
  /** Where the company's public reviews are read; absent in older answers. */
  companyId?: string;
  companyName: string;
  /** True when the company is verified: students see a badge. */
  companyVerified?: boolean;
  companySector: string;
  applicants?: number;
  myApplication?: ApplicationStatus;
  createdAt: string;
}

export interface OpportunityForm {
  title: string;
  description: string;
  type: MarketType | '';
  mode: MarketMode | '';
  city: string;
  budgetMin: number | null;
  budgetMax: number | null;
  deadline: string;
}

export type CompanyDocKind = 'REGISTRY_EXTRACT' | 'REPRESENTATIVE_ID';

/** The verification of a business: the same shape as the student's where it can be. */
export interface CompanyVerificationState {
  status: 'NOT_STARTED' | 'DRAFT' | 'PENDING' | 'APPROVED' | 'REJECTED';
  attempt: number;
  currentPrivacyVersion: string;
  details?: { legalName: string; taxId: string; registryNumber: string; representativeName: string };
  documents: { kind: CompanyDocKind; fileName: string; sizeBytes: number }[];
  consent?: { version: string; acceptedAt: string };
  submittedAt?: string;
  decision?: { reasonCode?: string; note?: string; decidedAt: string };
  validUntil?: string;
}

export interface Company {
  /** True when a reviewer verified the company and it has not run out. */
  verified?: boolean;
  name: string;
  sector: string;
  city: string;
  description: string;
  website?: string;
}

export interface MyApplication {
  id: string;
  opportunityId: string;
  opportunityTitle: string;
  companyName: string;
  status: ApplicationStatus;
  message: string;
  createdAt: string;
  /** What the student asked for this job, in TND (absent when they gave no price). */
  offerPrice?: number;
  hasCv: boolean;
}

/** One message of a chat; `mine` tells which side to draw it on. */
export interface ChatMessage {
  id: string;
  senderId: string;
  mine: boolean;
  body: string;
  createdAt: string;
}

/** An open conversation (an accepted application) with its last message and what is unread. */
export interface ChatConversation {
  applicationId: string;
  opportunityTitle: string;
  otherName: string;
  lastBody?: string;
  lastAt?: string;
  unread: number;
}

export interface Applicant {
  id: string;
  studentId: string;
  studentName: string;
  school: string;
  fieldOfStudy: string;
  message: string;
  status: ApplicationStatus;
  createdAt: string;
  /** What the candidate asks for the job, in TND (absent when they gave no price). */
  offerPrice?: number;
  /** The candidate attached a CV when applying; it is downloaded with the business's own token. */
  hasCv: boolean;
  cvFileName?: string;
}

/** The CV a student keeps on their profile. The file itself is never returned to the student. */
export interface CvInfo {
  present: boolean;
  fileName?: string;
  sizeBytes?: number;
  uploadedAt?: string;
}

/** A portfolio project; `images` are in display order and their `url` is a public random address. */
export interface Project {
  id: string;
  title: string;
  description: string;
  link?: string;
  tags: string[];
  visible: boolean;
  images: { id: string; url: string }[];
  /** Extra links and videos of the project. */
  links: ProjectLink[];
  createdAt: string;
}

export interface ProjectLink {
  id: string;
  kind: 'LINK' | 'VIDEO';
  url: string;
}

export interface ProjectForm {
  title: string;
  description: string;
  link: string;
  tags: string;
  visible: boolean;
}

export type AiPurpose = 'student_help' | 'business_brief';

export interface AiConversation {
  id: string;
  purpose: AiPurpose;
  createdAt: string;
}

export interface AiMessage {
  role: 'user' | 'assistant';
  content: string;
}

export interface AiReply {
  text: string;
  promptVersion: string;
  language: string;
  notice: string;
  remaining: number;
}

export type AiFillForm = 'PROJECT_DESCRIPTION' | 'COMPANY_DESCRIPTION' | 'APPLICATION_MESSAGE';

export interface AiFill {
  text: string;
  notice: string;
  remaining: number;
}

export interface AiBrief {
  title: string;
  description: string;
  budget: { min: number; max: number; currency: string; basedOn: number } | null;
  notice: string;
  remaining: number;
}
