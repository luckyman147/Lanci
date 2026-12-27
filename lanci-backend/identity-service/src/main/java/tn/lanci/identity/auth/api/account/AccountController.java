package tn.lanci.identity.auth.api.account;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tn.lanci.identity.auth.api.dto.AuthRequests.EmailRequest;
import tn.lanci.identity.auth.api.dto.AuthRequests.RegisterRequest;
import tn.lanci.identity.auth.api.dto.AuthRequests.ResetRequest;
import tn.lanci.identity.auth.api.dto.AuthRequests.TokenRequest;
import tn.lanci.identity.auth.app.AuthFacade;
import tn.lanci.identity.auth.app.AuthModels.RegisterCommand;
import tn.lanci.identity.auth.app.AuthModels.RegisterResult;
import tn.lanci.platform.security.permission.PublicEndpoint;

/** Sign-up, email confirmation and password reset: everything a visitor does before signing in. */
@RestController
@RequestMapping("/api/v1/auth")
public class AccountController {

  private final AuthFacade auth;

  AccountController(AuthFacade auth) {
    this.auth = auth;
  }

  @PublicEndpoint
  @PostMapping("/register")
  @ResponseStatus(HttpStatus.CREATED)
  public RegisterResult register(@Valid @RequestBody RegisterRequest r) {
    return auth.register(new RegisterCommand(r.firstName(), r.lastName(), r.email(), r.password(),
        r.role(), r.locale(), r.termsVersion(), r.termsAccepted()));
  }

  @PublicEndpoint
  @PostMapping("/confirm-email")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void confirmEmail(@Valid @RequestBody TokenRequest r) {
    auth.confirmEmail(r.token());
  }

  @PublicEndpoint
  @PostMapping("/resend-confirmation")
  @ResponseStatus(HttpStatus.ACCEPTED)
  public void resendConfirmation(@Valid @RequestBody EmailRequest r) {
    auth.resendConfirmation(r.email());
  }

  @PublicEndpoint
  @PostMapping("/forgot-password")
  @ResponseStatus(HttpStatus.ACCEPTED)
  public void forgotPassword(@Valid @RequestBody EmailRequest r) {
    auth.requestPasswordReset(r.email());
  }

  @PublicEndpoint
  @PostMapping("/reset-password")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void resetPassword(@Valid @RequestBody ResetRequest r) {
    auth.resetPassword(r.token(), r.newPassword());
  }
}
