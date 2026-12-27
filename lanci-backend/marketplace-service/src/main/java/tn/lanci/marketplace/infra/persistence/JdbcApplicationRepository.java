package tn.lanci.marketplace.infra.persistence;

import static tn.lanci.marketplace.infra.persistence.support.Sql.instant;
import static tn.lanci.marketplace.infra.persistence.support.Sql.ts;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tn.lanci.marketplace.app.MarketModels.ApplicantView;
import tn.lanci.marketplace.app.MarketModels.MyApplicationView;
import tn.lanci.marketplace.app.port.MarketPorts.ApplicationRepository;

import tn.lanci.marketplace.domain.application.Application;
import tn.lanci.marketplace.domain.application.Application.Applicant;
import tn.lanci.marketplace.domain.application.ApplicationStatus;
import tn.lanci.marketplace.domain.error.MarketError;
import tn.lanci.marketplace.domain.error.MarketException;

@Repository
public class JdbcApplicationRepository implements ApplicationRepository {

  private final JdbcClient jdbc;

  JdbcApplicationRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public void insert(Application a, Instant now) {
    try {
      jdbc.sql("INSERT INTO applications (id, opportunity_id, student_id, student_name, school, field_of_study,"
              + " message, status, created_at, updated_at) VALUES (:id, :opp, :student, :name, :school, :field,"
              + " :message, :status, :now, :now)")
          .param("id", a.id()).param("opp", a.opportunityId()).param("student", a.applicant().studentId())
          .param("name", a.applicant().name()).param("school", a.applicant().school())
          .param("field", a.applicant().fieldOfStudy()).param("message", a.message())
          .param("status", a.status().name()).param("now", ts(now)).update();
    } catch (DuplicateKeyException e) {
      throw new MarketException(MarketError.ALREADY_APPLIED, "You already applied to this opportunity");
    }
  }

  @Override
  public void attachDetails(UUID applicationId, Integer offerPrice, UUID cvId, String cvFileName) {
    jdbc.sql("UPDATE applications SET offer_price = :price, cv_id = :cv, cv_file_name = :name WHERE id = :id")
        .param("price", offerPrice).param("cv", cvId).param("name", cvFileName).param("id", applicationId).update();
  }

  @Override
  public Optional<CvRef> cvOf(UUID applicationId, UUID companyId) {
    return jdbc.sql("SELECT a.cv_id, a.cv_file_name FROM applications a JOIN opportunities o ON o.id = a.opportunity_id"
            + " WHERE a.id = :id AND o.company_id = :company AND a.cv_id IS NOT NULL")
        .param("id", applicationId).param("company", companyId)
        .query((rs, i) -> new CvRef(rs.getObject("cv_id", UUID.class), rs.getString("cv_file_name")))
        .optional();
  }

  @Override
  public void save(Application a, Instant now) {
    jdbc.sql("UPDATE applications SET status = :status, updated_at = :now WHERE id = :id")
        .param("status", a.status().name()).param("now", ts(now)).param("id", a.id()).update();
  }

  @Override
  public Optional<Application> findForCompany(UUID applicationId, UUID companyId) {
    return jdbc.sql("SELECT a.* FROM applications a JOIN opportunities o ON o.id = a.opportunity_id"
            + " WHERE a.id = :id AND o.company_id = :company")
        .param("id", applicationId).param("company", companyId)
        .query((rs, i) -> new Application(rs.getObject("id", UUID.class), rs.getObject("opportunity_id", UUID.class),
            new Applicant(rs.getObject("student_id", UUID.class), rs.getString("student_name"),
                rs.getString("school"), rs.getString("field_of_study")),
            rs.getString("message"), ApplicationStatus.valueOf(rs.getString("status"))))
        .optional();
  }

  @Override
  public List<MyApplicationView> ofStudent(UUID studentId) {
    return jdbc.sql("SELECT a.id, a.opportunity_id, a.status, a.message, a.created_at, a.offer_price, a.cv_id,"
            + " o.title, c.name AS company"
            + " FROM applications a JOIN opportunities o ON o.id = a.opportunity_id"
            + " JOIN companies c ON c.id = o.company_id WHERE a.student_id = :s ORDER BY a.created_at DESC")
        .param("s", studentId)
        .query((rs, i) -> new MyApplicationView(rs.getObject("id", UUID.class),
            rs.getObject("opportunity_id", UUID.class), rs.getString("title"), rs.getString("company"),
            rs.getString("status"), rs.getString("message"), instant(rs, "created_at"),
            (Integer) rs.getObject("offer_price"), rs.getObject("cv_id") != null))
        .list();
  }

  @Override
  public List<ApplicantView> applicants(UUID opportunityId) {
    return jdbc.sql("SELECT * FROM applications WHERE opportunity_id = :o ORDER BY created_at ASC")
        .param("o", opportunityId)
        .query((rs, i) -> new ApplicantView(rs.getObject("id", UUID.class), rs.getObject("student_id", UUID.class),
            rs.getString("student_name"),
            rs.getString("school"), rs.getString("field_of_study"), rs.getString("message"),
            rs.getString("status"), instant(rs, "created_at"),
            (Integer) rs.getObject("offer_price"), rs.getObject("cv_id") != null, rs.getString("cv_file_name")))
        .list();
  }

  @Override
  public void markSeen(UUID opportunityId, Instant now) {
    jdbc.sql("UPDATE applications SET status = 'SEEN', updated_at = :now WHERE opportunity_id = :o AND status = 'SENT'")
        .param("now", ts(now)).param("o", opportunityId).update();
  }
}
