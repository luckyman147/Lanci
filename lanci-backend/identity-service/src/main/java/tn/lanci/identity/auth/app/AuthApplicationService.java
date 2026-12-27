package tn.lanci.identity.auth.app;

import java.util.UUID;
import org.springframework.stereotype.Service;
import tn.lanci.identity.auth.app.AuthModels.LoginCommand;
import tn.lanci.identity.auth.app.AuthModels.RegisterCommand;
import tn.lanci.identity.auth.app.AuthModels.RegisterResult;
import tn.lanci.identity.auth.app.AuthModels.SessionResult;
import tn.lanci.identity.auth.app.AuthModels.TotpSetup;
import tn.lanci.identity.auth.app.AuthModels.UpdateProfileCommand;
import tn.lanci.identity.auth.app.AuthModels.UserView;
import tn.lanci.identity.auth.app.mfa.TotpEnrolment;
import tn.lanci.identity.auth.app.password.RequestPasswordReset;
import tn.lanci.identity.auth.app.password.ResetPassword;
import tn.lanci.identity.auth.app.profile.ProfileUseCases;
import tn.lanci.identity.auth.app.session.Logout;
import tn.lanci.identity.auth.app.session.RefreshSession;
import tn.lanci.identity.auth.app.signin.Login;
import tn.lanci.identity.auth.app.signup.ConfirmEmail;
import tn.lanci.identity.auth.app.signup.RegisterUser;
import tn.lanci.identity.auth.app.signup.ResendConfirmation;
import tn.lanci.identity.auth.domain.session.ClientApp;

/** Delegates each story to its use case. */
@Service
public class AuthApplicationService implements AuthFacade {

  private final RegisterUser registerUser;
  private final ConfirmEmail confirmEmail;
  private final ResendConfirmation resendConfirmation;
  private final Login login;
  private final RefreshSession refreshSession;
  private final Logout logout;
  private final RequestPasswordReset requestPasswordReset;
  private final ResetPassword resetPassword;
  private final TotpEnrolment totpEnrolment;
  private final ProfileUseCases profiles;

  AuthApplicationService(
      RegisterUser registerUser,
      ConfirmEmail confirmEmail,
      ResendConfirmation resendConfirmation,
      Login login,
      RefreshSession refreshSession,
      Logout logout,
      RequestPasswordReset requestPasswordReset,
      ResetPassword resetPassword,
      TotpEnrolment totpEnrolment,
      ProfileUseCases profiles) {
    this.registerUser = registerUser;
    this.confirmEmail = confirmEmail;
    this.resendConfirmation = resendConfirmation;
    this.login = login;
    this.refreshSession = refreshSession;
    this.logout = logout;
    this.requestPasswordReset = requestPasswordReset;
    this.resetPassword = resetPassword;
    this.totpEnrolment = totpEnrolment;
    this.profiles = profiles;
  }

  @Override
  public RegisterResult register(RegisterCommand cmd) {
    return registerUser.execute(cmd);
  }

  @Override
  public void confirmEmail(String token) {
    confirmEmail.execute(token);
  }

  @Override
  public void resendConfirmation(String email) {
    resendConfirmation.execute(email);
  }

  @Override
  public SessionResult login(LoginCommand cmd) {
    return login.execute(cmd);
  }

  @Override
  public SessionResult refresh(String refreshToken, ClientApp app) {
    return refreshSession.execute(refreshToken, app);
  }

  @Override
  public void logout(String refreshToken) {
    logout.execute(refreshToken);
  }

  @Override
  public void requestPasswordReset(String email) {
    requestPasswordReset.execute(email);
  }

  @Override
  public void resetPassword(String token, String newPassword) {
    resetPassword.execute(token, newPassword);
  }

  @Override
  public UserView me(UUID userId) {
    return profiles.me(userId);
  }

  @Override
  public UserView updateProfile(UUID userId, UpdateProfileCommand cmd) {
    return profiles.updateProfile(userId, cmd);
  }

  @Override
  public TotpSetup startTotpEnrolment(UUID userId) {
    return totpEnrolment.start(userId);
  }

  @Override
  public SessionResult activateTotp(UUID userId, String code, ClientApp app) {
    return totpEnrolment.activate(userId, code, app);
  }
}
