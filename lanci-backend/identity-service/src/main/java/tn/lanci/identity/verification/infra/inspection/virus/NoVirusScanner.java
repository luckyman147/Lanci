package tn.lanci.identity.verification.infra.inspection.virus;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;

/** Local work only: no scanner is configured, so every file is treated as clean. Production sets ClamAV. */
@Component
@ConditionalOnExpression("'${lanci.verification.clamav-host:}' == ''")
public class NoVirusScanner implements VirusScanner {

  private static final Logger LOG = LoggerFactory.getLogger(NoVirusScanner.class);

  NoVirusScanner() {
    LOG.warn("No virus scanner configured (lanci.verification.clamav-host): uploads are NOT scanned");
  }

  @Override
  public boolean isClean(byte[] file) {
    return true;
  }
}
