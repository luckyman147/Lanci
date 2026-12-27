import { HttpClient, HttpEvent } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  EmailCodeSent, NotificationCategory, NotificationsView, PrivacyView, ProfileView, RegisterRequest, SecondFactorMethod, SecondFactorView, SessionResponse, TotpSetup, UserView,
} from './models';

const BASE = '/api/v1/auth';

/** One method per endpoint. Headers and tokens are added by the interceptors. */
@Injectable({ providedIn: 'root' })
export class AuthApi {
  private readonly http = inject(HttpClient);

  register(body: RegisterRequest): Observable<{ id: string; status: string }> {
    return this.http.post<{ id: string; status: string }>(`${BASE}/register`, body);
  }

  confirmEmail(token: string): Observable<void> {
    return this.http.post<void>(`${BASE}/confirm-email`, { token });
  }

  resendConfirmation(email: string): Observable<void> {
    return this.http.post<void>(`${BASE}/resend-confirmation`, { email });
  }

  /** {@code otp}: the code from the authenticator app, asked of team members after the password. */
  login(email: string, password: string, otp?: string): Observable<SessionResponse> {
    return this.http.post<SessionResponse>(`${BASE}/login`, otp ? { email, password, otp } : { email, password });
  }

  /** First sign-in of a team member: the secret to put in an authenticator app (needs the short enrolment token). */
  startStaffTotp(enrolmentToken: string): Observable<TotpSetup> {
    return this.http.post<TotpSetup>(`${BASE}/totp/setup`, {}, { headers: { Authorization: `Bearer ${enrolmentToken}` } });
  }

  activateStaffTotp(enrolmentToken: string, code: string): Observable<SessionResponse> {
    return this.http.post<SessionResponse>(`${BASE}/totp/activate`, { code }, { headers: { Authorization: `Bearer ${enrolmentToken}` } });
  }

  refresh(): Observable<SessionResponse> {
    return this.http.post<SessionResponse>(`${BASE}/refresh`, {});
  }

  logout(): Observable<void> {
    return this.http.post<void>(`${BASE}/logout`, {});
  }

  forgotPassword(email: string): Observable<void> {
    return this.http.post<void>(`${BASE}/forgot-password`, { email });
  }

  resetPassword(token: string, newPassword: string): Observable<void> {
    return this.http.post<void>(`${BASE}/reset-password`, { token, newPassword });
  }

  // ---- second step of the sign-in (turned on by the person; see features/account/second-factor-settings) ----

  sendSecondStepCode(challengeToken: string): Observable<EmailCodeSent> {
    return this.http.post<EmailCodeSent>(`${BASE}/second-factor/login/email-code`, { challengeToken });
  }

  verifySecondStep(challengeToken: string, method: SecondFactorMethod, code: string): Observable<SessionResponse> {
    return this.http.post<SessionResponse>(`${BASE}/second-factor/login/verify`, { challengeToken, method, code });
  }

  secondFactor(): Observable<SecondFactorView> {
    return this.http.get<SecondFactorView>(`${BASE}/second-factor`);
  }

  startTotp(): Observable<TotpSetup> {
    return this.http.post<TotpSetup>(`${BASE}/second-factor/totp/setup`, {});
  }

  confirmTotp(code: string): Observable<SecondFactorView> {
    return this.http.post<SecondFactorView>(`${BASE}/second-factor/totp/confirm`, { code });
  }

  sendSettingsCode(purpose: 'ENABLE' | 'DISABLE'): Observable<EmailCodeSent> {
    return this.http.post<EmailCodeSent>(`${BASE}/second-factor/email/send`, { purpose });
  }

  enableEmailFactor(code: string): Observable<SecondFactorView> {
    return this.http.post<SecondFactorView>(`${BASE}/second-factor/email/enable`, { code });
  }

  setSecondFactorMethod(method: SecondFactorMethod): Observable<SecondFactorView> {
    return this.http.put<SecondFactorView>(`${BASE}/second-factor/method`, { method });
  }

  disableSecondFactor(password: string, method: SecondFactorMethod, code: string): Observable<void> {
    return this.http.post<void>(`${BASE}/second-factor/disable`, { password, method, code });
  }

  notifications(): Observable<NotificationsView> {
    return this.http.get<NotificationsView>(`${BASE}/me/notifications`);
  }

  setNotification(category: NotificationCategory, enabled: boolean): Observable<NotificationsView> {
    return this.http.put<NotificationsView>(`${BASE}/me/notifications`, { category, enabled });
  }

  privacy(): Observable<PrivacyView> {
    return this.http.get<PrivacyView>(`${BASE}/me/privacy`);
  }

  /** The account data as the API's JSON (the screen turns it into a file). */
  exportData(): Observable<Record<string, unknown>> {
    return this.http.get<Record<string, unknown>>(`${BASE}/me/export`);
  }

  /** The picture of the person, as a small JPEG or PNG; progress events tell how much was sent. */
  setAvatar(file: Blob): Observable<HttpEvent<UserView>> {
    const data = new FormData();
    data.append('file', file, 'avatar.jpg');
    return this.http.put<UserView>(`${BASE}/me/avatar`, data, { reportProgress: true, observe: 'events' });
  }

  removeAvatar(): Observable<UserView> {
    return this.http.delete<UserView>(`${BASE}/me/avatar`);
  }

  me(): Observable<UserView> {
    return this.http.get<UserView>(`${BASE}/me`);
  }

  updateProfile(changes: Partial<ProfileView>): Observable<UserView> {
    return this.http.put<UserView>(`${BASE}/me/profile`, changes);
  }
}
