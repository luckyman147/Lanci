package tn.lanci.identity.auth.app;

import java.util.UUID;
import tn.lanci.identity.auth.app.AuthModels.LoginCommand;
import tn.lanci.identity.auth.app.AuthModels.RegisterCommand;
import tn.lanci.identity.auth.app.AuthModels.RegisterResult;
import tn.lanci.identity.auth.app.AuthModels.SessionResult;
import tn.lanci.identity.auth.app.AuthModels.TotpSetup;
import tn.lanci.identity.auth.app.AuthModels.UpdateProfileCommand;
import tn.lanci.identity.auth.app.AuthModels.UserView;
import tn.lanci.identity.auth.domain.session.ClientApp;

/** Public interface of the auth module (architecture v1.3 module rule); the API calls only this. */
public interface AuthFacade {

  RegisterResult register(RegisterCommand cmd);

  void confirmEmail(String token);

  void resendConfirmation(String email);

  SessionResult login(LoginCommand cmd);

  SessionResult refresh(String refreshToken, ClientApp app);

  void logout(String refreshToken);

  void requestPasswordReset(String email);

  void resetPassword(String token, String newPassword);

  UserView me(UUID userId);

  UserView updateProfile(UUID userId, UpdateProfileCommand cmd);

  TotpSetup startTotpEnrolment(UUID userId);

  SessionResult activateTotp(UUID userId, String code, ClientApp app);
}
