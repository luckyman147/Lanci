package tn.lanci.identity.verification.infra.account;

import java.util.UUID;
import org.springframework.stereotype.Component;
import tn.lanci.identity.auth.app.AuthFacade;
import tn.lanci.identity.auth.app.AuthModels.UserView;
import tn.lanci.identity.verification.app.port.VerificationPorts.Account;
import tn.lanci.identity.verification.app.port.VerificationPorts.AccountDirectory;

/** Reads names, email and language from the auth module, only through its facade. */
@Component
public class AuthAccountDirectory implements AccountDirectory {

  private final AuthFacade auth;

  AuthAccountDirectory(AuthFacade auth) {
    this.auth = auth;
  }

  @Override
  public Account find(UUID userId) {
    UserView user = auth.me(userId);
    var p = user.profile();
    return new Account(user.id(), user.email(), p.firstName(), p.lastName(), p.displayName(), p.locale());
  }
}
