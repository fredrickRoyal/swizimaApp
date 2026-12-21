package com.swizima.stafftrackapi.service.impl;

import com.swizima.stafftrackapi.entity.OutOfOfficeNotification;
import com.swizima.stafftrackapi.entity.OutOfOfficeReportBack;
import com.swizima.stafftrackapi.entity.ReportBackManagementAction;
import com.swizima.stafftrackapi.entity.StaffMember;
import com.swizima.stafftrackapi.entity.Supervisor;
import com.swizima.stafftrackapi.entity.UserAccount;
import com.swizima.stafftrackapi.entity.enums.RecordStatus;
import com.swizima.stafftrackapi.entity.enums.UnitHeadApprovalStatus;
import com.swizima.stafftrackapi.repository.StaffMemberRepository;
import com.swizima.stafftrackapi.repository.SupervisorRepository;
import com.swizima.stafftrackapi.repository.UserAccountRepository;
import com.swizima.stafftrackapi.service.NotificationChannelConfigService;
import com.swizima.stafftrackapi.service.SupervisorNotificationService;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.HtmlUtils;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class SupervisorNotificationServiceImpl implements SupervisorNotificationService {

    private final SupervisorRepository supervisorRepository;
    private final UserAccountRepository userAccountRepository;
    private final StaffMemberRepository staffMemberRepository;
    private final NotificationChannelConfigService channelConfigService;
    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final OutOfOfficePdfGenerator pdfGenerator;
    private final RestClient restClient = buildRestClient();

    private static RestClient buildRestClient() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(15000);
        return RestClient.builder().requestFactory(factory).build();
    }

    @Value("${app.notifications.supervisors.enabled:true}")
    private boolean notificationsEnabled;

    @Value("${app.mail.from:no-reply@swizima.com}")
    private String mailFrom;

    @Value("${app.mail.from-name:Staff Out-of-Office notification}")
    private String mailFromName;

    @Value("${spring.mail.username:swizimaapp@gmail.com}")
    private String smtpUsername;

    @Value("${app.users-api.base-url:http://localhost:8085}")
    private String usersApiBaseUrl;

    @Value("${app.notifications.portal-base-url:http://localhost:4300}")
    private String portalBaseUrl;

    @Value("${app.notifications.pdf-outbox-dir:/tmp/swizima-files/outbox-reports}")
    private String pdfOutboxDir;

    @Value("${app.whatsapp.service.enabled:true}")
    private boolean whatsAppServiceEnabled;

    @Value("${app.whatsapp.service.base-url:http://localhost:8088}")
    private String whatsAppServiceBaseUrl;

    @Value("${app.whatsapp.service.api-key:swz-wa-relay-2026-secret}")
    private String whatsAppServiceApiKey;

    @Value("${app.whatsapp.meta.enabled:false}")
    private boolean metaWhatsAppEnabled;

    @Value("${app.whatsapp.meta.base-url:https://graph.facebook.com}")
    private String metaBaseUrl;

    @Value("${app.whatsapp.meta.api-version:v25.0}")
    private String metaApiVersion;

    @Value("${app.whatsapp.meta.phone-number-id:1503783962810442}")
    private String metaPhoneNumberId;

    @Value("${app.whatsapp.meta.access-token:}")
    private String metaAccessToken;

    @Value("${app.whatsapp.meta.template-name:3p_direct_integration_test_template}")
    private String metaTemplateName;

    @Value("${app.whatsapp.meta.unit-head-template-name:staff_ooo_unit_head_review}")
    private String unitHeadTemplateName;

    @Value("${app.whatsapp.meta.overall-head-template-name:staff_ooo_overall_head}")
    private String overallHeadTemplateName;

    @Value("${app.whatsapp.meta.overall-head-language-code:en}")
    private String overallHeadLanguageCode;

    @Value("${app.whatsapp.meta.report-back-template-name:staff_ooo_back_to_office_report}")
    private String reportBackTemplateName;

    @Value("${app.whatsapp.meta.language-code:en_US}")
    private String metaLanguageCode;

    @Override
    public void notifyOutOfOfficeCreated(OutOfOfficeNotification notification) {
        if (!notificationsEnabled || notification == null) {
            return;
        }
        Supervisor selectedUnitHead = resolveSelectedUnitHeadRecipient(notification);
        List<Supervisor> recipients;
        boolean isUnitHeadStage;

        if (notification.getUnitHeadApprovalStatus() == UnitHeadApprovalStatus.NOT_REQUIRED) {
            recipients = getActiveSupervisorsByCategory("OVERALL_HEAD");
            isUnitHeadStage = false;
        } else if (selectedUnitHead != null) {
            recipients = List.of(selectedUnitHead);
            isUnitHeadStage = true;
        } else {
            List<Supervisor> unitHeads = getActiveSupervisorsByCategory("UNIT_HEAD");
            if (!unitHeads.isEmpty()) {
                recipients = unitHeads;
                isUnitHeadStage = true;
            } else {
                recipients = getActiveSupervisorsByCategory("OVERALL_HEAD");
                isUnitHeadStage = false;
            }
        }

        if (recipients.isEmpty()) {
            log.info("No Unit Head / active supervisors configured to notify for Out-of-Office {}",
                    notification.getReferenceNumber());
            return;
        }

        String subject = isUnitHeadStage
                ? String.format("Action Required: Staff Out-of-Office Notification - %s",
                notification.getOfficerName())
                : "Staff Out-of-Office Notification";

        String plainAndWhatsAppText = isUnitHeadStage
                ? buildUnitHeadReviewWhatsAppText(notification)
                : buildCreatedWhatsAppText(notification);
        String htmlBody = isUnitHeadStage
                ? buildUnitHeadReviewEmailHtml(notification)
                : buildCreatedEmailHtml(notification);
        String pdfFilename = buildPdfFilename(notification);
        String eventType = isUnitHeadStage ? "OUT_OF_OFFICE_UNIT_HEAD_REVIEW" : "OUT_OF_OFFICE_CREATED";
        String refNo = notification.getReferenceNumber();

        String waTemplate = isUnitHeadStage ? unitHeadTemplateName : overallHeadTemplateName;
        String recipientGreeting = isUnitHeadStage
                ? (notification.getUnitHeadName() != null && !notification.getUnitHeadName().isBlank()
                ? notification.getUnitHeadName().trim()
                : "Sir")
                : "Sir";
        List<String> waHeaderParams = List.of(safe(refNo));
        List<String> waBodyParams = buildTemplateBodyParams(notification, recipientGreeting);
        List<String> waButtonParams = List.of(
                notification.getId() + "/email-action?decision=accept",
                notification.getId() + "/reject"
        );

        // Dispatch Email and WhatsApp independently on separate async tasks
        CompletableFuture.runAsync(() -> {
            byte[] pdfBytes = pdfGenerator.generateReportPdf(notification);
            dispatchEmailToSupervisors(
                    recipients,
                    subject,
                    plainAndWhatsAppText,
                    htmlBody,
                    pdfBytes,
                    pdfFilename,
                    eventType,
                    refNo
            );
        });
        CompletableFuture.runAsync(() -> dispatchWhatsAppToSupervisors(
                recipients,
                plainAndWhatsAppText,
                waTemplate,
                waHeaderParams,
                waBodyParams,
                waButtonParams,
                eventType,
                refNo
        )).exceptionally(ex -> {
            log.error("Async WhatsApp dispatch failed for {}: {}", refNo, ex.getMessage(), ex);
            return null;
        });
    }

    @Override
    public void notifyOverallHeadsAfterUnitHeadAcceptance(OutOfOfficeNotification notification) {
        if (!notificationsEnabled || notification == null) {
            return;
        }
        List<Supervisor> overallHeads = getActiveSupervisorsByCategory("OVERALL_HEAD");
        if (overallHeads.isEmpty()) {
            log.info("No active Overall Head supervisors configured to notify after Unit Head acceptance for {}",
                    notification.getReferenceNumber());
            return;
        }

        String subject = "Staff Out-of-Office Notification";

        String plainAndWhatsAppText = buildOverallHeadFyiWhatsAppText(notification);
        String htmlBody = buildOverallHeadFyiEmailHtml(notification);
        String pdfFilename = buildPdfFilename(notification);
        String refNo = notification.getReferenceNumber();

        CompletableFuture.runAsync(() -> {
            byte[] pdfBytes = pdfGenerator.generateReportPdf(notification);
            dispatchToAllSupervisors(
                    overallHeads,
                    subject,
                    plainAndWhatsAppText,
                    htmlBody,
                    pdfBytes,
                    pdfFilename,
                    "OUT_OF_OFFICE_ACCEPTED_BY_UNIT_HEAD",
                    refNo,
                    overallHeadTemplateName,
                    List.of(safe(refNo)),
                    buildTemplateBodyParams(notification, "Sir"),
                    List.of(notification.getId() + "/email-action?decision=accept", notification.getId() + "/reject")
            );
        });
    }

    @Override
    public void notifyOfficerOfUnitHeadDecision(OutOfOfficeNotification notification) {
        if (!notificationsEnabled || notification == null) {
            return;
        }
        UnitHeadApprovalStatus decision = notification.getUnitHeadApprovalStatus();
        if (decision != UnitHeadApprovalStatus.ACCEPTED && decision != UnitHeadApprovalStatus.REJECTED) {
            return;
        }

        boolean accepted = decision == UnitHeadApprovalStatus.ACCEPTED;
        String pdfFilename = buildPdfFilename(notification);
        String refNo = notification.getReferenceNumber();

        Supervisor creatorRecipient = resolveCreatorRecipient(notification);
        Supervisor actorRecipient = resolveDecisionActorRecipient(notification);

        if (creatorRecipient == null) {
            log.info("Could not resolve email or phone for Out-of-Office initiator '{}' ({})",
                    notification.getOfficerName(), refNo);
        }
        if (actorRecipient == null) {
            log.info("Could not resolve email or phone for decision actor '{}' ({})",
                    notification.getUnitHeadReviewedBy(), refNo);
        }
        if (creatorRecipient == null && actorRecipient == null) {
            return;
        }

        String creatorSubject = creatorRecipient != null
                ? String.format("Out-of-Office Notification %s - %s", accepted ? "Accepted" : "Rejected", safe(refNo))
                : null;
        String creatorText = creatorRecipient != null ? buildOfficerDecisionWhatsAppText(notification, accepted) : null;
        String creatorHtml = creatorRecipient != null ? buildOfficerDecisionEmailHtml(notification, accepted) : null;
        String creatorEventType = accepted ? "OUT_OF_OFFICE_CREATOR_NOTIFIED_ACCEPTED" : "OUT_OF_OFFICE_CREATOR_NOTIFIED_REJECTED";

        String actorSubject = actorRecipient != null
                ? String.format("Confirmation: Out-of-Office Notification %s - %s", accepted ? "Accepted" : "Rejected", safe(refNo))
                : null;
        String actorText = actorRecipient != null ? buildActorDecisionWhatsAppText(notification, accepted) : null;
        String actorHtml = actorRecipient != null ? buildActorDecisionEmailHtml(notification, accepted) : null;
        String actorEventType = accepted ? "OUT_OF_OFFICE_ACTOR_CONFIRMED_ACCEPTED" : "OUT_OF_OFFICE_ACTOR_CONFIRMED_REJECTED";

        CompletableFuture.runAsync(() -> {
            byte[] pdfBytes = pdfGenerator.generateReportPdf(notification);
            if (creatorRecipient != null) {
                dispatchToAllSupervisors(
                        List.of(creatorRecipient),
                        creatorSubject,
                        creatorText,
                        creatorHtml,
                        pdfBytes,
                        pdfFilename,
                        creatorEventType,
                        refNo
                );
            }
            if (actorRecipient != null) {
                dispatchToAllSupervisors(
                        List.of(actorRecipient),
                        actorSubject,
                        actorText,
                        actorHtml,
                        pdfBytes,
                        pdfFilename,
                        actorEventType,
                        refNo
                );
            }
        });
    }

    @Override
    public void notifyReportBackSubmitted(OutOfOfficeNotification notification, OutOfOfficeReportBack reportBack) {
        if (!notificationsEnabled || notification == null || reportBack == null) {
            return;
        }
        List<Supervisor> recipients = new ArrayList<>();
        Supervisor selectedUnitHead = resolveSelectedUnitHeadRecipient(notification);
        if (selectedUnitHead != null) {
            recipients.add(selectedUnitHead);
        }
        Supervisor decisionActor = resolveDecisionActorRecipient(notification);
        if (decisionActor != null) {
            recipients.add(decisionActor);
        }
        recipients.addAll(getActiveSupervisorsByCategory("OVERALL_HEAD"));
        if (recipients.isEmpty()) {
            recipients.addAll(getActiveSupervisors());
        }

        if (recipients.isEmpty()) {
            log.info("No Unit Head or Overall Head supervisors configured to notify for Report Back {}",
                    notification.getReferenceNumber());
            return;
        }

        String subject = "Back to Office Report";

        String plainAndWhatsAppText = buildReportBackWhatsAppText(notification, reportBack);
        String htmlBody = buildReportBackEmailHtml(notification, reportBack);
        String pdfFilename = buildPdfFilename(notification);
        String refNo = notification.getReferenceNumber();

        CompletableFuture.runAsync(() -> {
            byte[] pdfBytes = pdfGenerator.generateReportPdf(notification);
            dispatchToAllSupervisors(
                    recipients,
                    subject,
                    plainAndWhatsAppText,
                    htmlBody,
                    pdfBytes,
                    pdfFilename,
                    "REPORT_BACK_SUBMITTED",
                    refNo,
                    reportBackTemplateName,
                    List.of(safe(refNo)),
                    buildReportBackTemplateBodyParams(notification, reportBack),
                    List.of(notification.getId() + "/view-report")
            );
        });
    }

    private Supervisor resolveSelectedUnitHeadRecipient(OutOfOfficeNotification n) {
        String name = n.getUnitHeadName();
        String email = n.getUnitHeadEmail();
        String phone = n.getUnitHeadPhone();
        Supervisor dbSup = null;

        if (n.getUnitHeadSupervisorId() != null) {
            Supervisor rawSup = supervisorRepository
                    .findByIdAndRecordStatusNot(n.getUnitHeadSupervisorId(), RecordStatus.DELETED)
                    .orElse(null);
            if (rawSup != null) {
                if (isInactiveStatus(rawSup.getStatus())) {
                    return null;
                }
                dbSup = rawSup;
                name = firstNonBlank(name, dbSup.getName());
                email = firstNonBlank(email, dbSup.getEmail());
                phone = firstNonBlank(phone, dbSup.getPhone());
            } else {
                UserAccount dbUser = userAccountRepository
                        .findByIdAndRecordStatusNot(n.getUnitHeadSupervisorId(), RecordStatus.DELETED)
                        .filter(u -> !isInactiveStatus(u.getStatus()))
                        .orElse(null);
                if (dbUser != null) {
                    name = firstNonBlank(name, dbUser.getFullName());
                    email = firstNonBlank(email, dbUser.getEmail());
                    phone = firstNonBlank(phone, dbUser.getPhone());
                }
            }
        }

        if ((email == null || email.isBlank() || phone == null || phone.isBlank())
                && n.getSupervisorConfirmations() != null) {
            for (var sc : n.getSupervisorConfirmations()) {
                if ("UNIT_HEAD".equalsIgnoreCase(sc.getSupervisorCategory())) {
                    name = firstNonBlank(name, sc.getSupervisorName());
                    email = firstNonBlank(email, sc.getSupervisorEmail());
                    phone = firstNonBlank(phone, sc.getSupervisorPhone());
                    if (email != null && !email.isBlank() && phone != null && !phone.isBlank()) break;
                }
            }
        }

        if ((email == null || email.isBlank() || phone == null || phone.isBlank())
                && name != null && !name.isBlank()) {
            String targetName = name.trim();
            for (Supervisor s : getActiveSupervisors()) {
                if (s.getName() != null && targetName.equalsIgnoreCase(s.getName().trim())) {
                    email = firstNonBlank(email, s.getEmail());
                    phone = firstNonBlank(phone, s.getPhone());
                    break;
                }
            }
            if (email == null || email.isBlank() || phone == null || phone.isBlank()) {
                for (UserAccount u : userAccountRepository.findAllByRecordStatusNotOrderByCreatedAtDesc(RecordStatus.DELETED)) {
                    if (!isInactiveStatus(u.getStatus())
                            && u.getFullName() != null
                            && targetName.equalsIgnoreCase(u.getFullName().trim())) {
                        email = firstNonBlank(email, u.getEmail());
                        phone = firstNonBlank(phone, u.getPhone());
                        break;
                    }
                }
            }
        }

        if ((email == null || email.isBlank()) && (phone == null || phone.isBlank())) {
            return null;
        }
        if (matchesInactiveSupervisor(email, phone)) {
            return null;
        }
        return Supervisor.builder()
                .id(dbSup != null ? dbSup.getId() : n.getUnitHeadSupervisorId())
                .name(name != null ? name : "Unit Head")
                .email(email)
                .phone(phone)
                .category("UNIT_HEAD")
                .status("ACTIVE")
                .build();
    }

    private Supervisor resolveCreatorRecipient(OutOfOfficeNotification n) {
        String email = null;
        String phone = null;
        String officerName = n.getOfficerName() != null ? n.getOfficerName().trim() : "";
        String normContactPhone = digitsOnly(n.getContactPhone());

        // 1. Direct lookup by staffMemberId on StaffMember and UserAccount
        if (n.getStaffMemberId() != null) {
            StaffMember staff = staffMemberRepository
                    .findByIdAndRecordStatusNot(n.getStaffMemberId(), RecordStatus.DELETED)
                    .orElse(null);
            if (staff != null) {
                email = firstNonBlank(email, firstNonBlank(staff.getEmail(), staff.getAlternativeEmail()));
                phone = firstNonBlank(phone, firstNonBlank(staff.getPhone(), staff.getAlternativePhone()));
            }
            UserAccount directUser = userAccountRepository
                    .findByIdAndRecordStatusNot(n.getStaffMemberId(), RecordStatus.DELETED)
                    .orElse(null);
            if (directUser != null) {
                email = firstNonBlank(email, directUser.getEmail());
                phone = firstNonBlank(phone, directUser.getPhone());
            }
        }

        // 2. Fallback match in system_user_accounts by staffId, fullName, or phone
        if (email == null || phone == null) {
            List<UserAccount> users = userAccountRepository
                    .findAllByRecordStatusNotOrderByCreatedAtDesc(RecordStatus.DELETED);
            for (UserAccount u : users) {
                boolean idMatch = n.getStaffMemberId() != null && n.getStaffMemberId().equals(u.getStaffId());
                boolean nameMatch = !officerName.isEmpty()
                        && u.getFullName() != null
                        && officerName.equalsIgnoreCase(u.getFullName().trim());
                String uPhone = digitsOnly(u.getPhone());
                boolean phoneMatch = normContactPhone.length() >= 7 && normContactPhone.equals(uPhone);
                if (idMatch || nameMatch || phoneMatch) {
                    email = firstNonBlank(email, u.getEmail());
                    phone = firstNonBlank(phone, u.getPhone());
                    if (email != null && phone != null) break;
                }
            }
        }

        // 3. Fallback match in staff_members by full name or phone
        if (email == null || phone == null) {
            List<StaffMember> staffList = staffMemberRepository
                    .findAllByRecordStatusNotOrderBySurnameAscLastNameAsc(RecordStatus.DELETED);
            for (StaffMember s : staffList) {
                String full1 = ((s.getSurname() != null ? s.getSurname() : "") + " "
                        + (s.getLastName() != null ? s.getLastName() : "")).trim();
                String full2 = ((s.getLastName() != null ? s.getLastName() : "") + " "
                        + (s.getSurname() != null ? s.getSurname() : "")).trim();
                boolean nameMatch = !officerName.isEmpty()
                        && (officerName.equalsIgnoreCase(full1) || officerName.equalsIgnoreCase(full2));
                String sPhone = digitsOnly(s.getPhone());
                boolean phoneMatch = normContactPhone.length() >= 7 && normContactPhone.equals(sPhone);
                if (nameMatch || phoneMatch) {
                    email = firstNonBlank(email, firstNonBlank(s.getEmail(), s.getAlternativeEmail()));
                    phone = firstNonBlank(phone, firstNonBlank(s.getPhone(), s.getAlternativePhone()));
                    if (email != null && phone != null) break;
                }
            }
        }

        phone = firstNonBlank(phone, n.getContactPhone());

        if ((email == null || email.isBlank()) && (phone == null || phone.isBlank())) {
            return null;
        }

        return Supervisor.builder()
                .id(n.getStaffMemberId())
                .name(!officerName.isEmpty() ? officerName : "Staff Officer")
                .email(email)
                .phone(phone)
                .status("ACTIVE")
                .build();
    }

    private Supervisor resolveDecisionActorRecipient(OutOfOfficeNotification n) {
        String reviewerName = firstNonBlank(n.getUnitHeadReviewedBy(), n.getUnitHeadName());
        String email = firstNonBlank(null, n.getUnitHeadEmail());
        String phone = firstNonBlank(null, n.getUnitHeadPhone());

        if (n.getUnitHeadSupervisorId() != null && (email == null || phone == null)) {
            Supervisor dbSup = supervisorRepository
                    .findByIdAndRecordStatusNot(n.getUnitHeadSupervisorId(), RecordStatus.DELETED)
                    .orElse(null);
            if (dbSup != null) {
                if (isInactiveStatus(dbSup.getStatus())) {
                    return null;
                }
                email = firstNonBlank(email, dbSup.getEmail());
                phone = firstNonBlank(phone, dbSup.getPhone());
                reviewerName = firstNonBlank(reviewerName, dbSup.getName());
            } else {
                UserAccount dbUser = userAccountRepository
                        .findByIdAndRecordStatusNot(n.getUnitHeadSupervisorId(), RecordStatus.DELETED)
                        .filter(u -> !isInactiveStatus(u.getStatus()))
                        .orElse(null);
                if (dbUser != null) {
                    email = firstNonBlank(email, dbUser.getEmail());
                    phone = firstNonBlank(phone, dbUser.getPhone());
                    reviewerName = firstNonBlank(reviewerName, dbUser.getFullName());
                }
            }
        }

        if (reviewerName != null && !reviewerName.isBlank() && (email == null || phone == null)) {
            List<UserAccount> users = userAccountRepository
                    .findAllByRecordStatusNotOrderByCreatedAtDesc(RecordStatus.DELETED);
            for (UserAccount u : users) {
                if (!isInactiveStatus(u.getStatus())
                        && ((u.getFullName() != null && reviewerName.equalsIgnoreCase(u.getFullName().trim()))
                        || (u.getEmail() != null && reviewerName.equalsIgnoreCase(u.getEmail().trim())))) {
                    email = firstNonBlank(email, u.getEmail());
                    phone = firstNonBlank(phone, u.getPhone());
                    break;
                }
            }
        }

        if ((email == null || email.isBlank()) && (phone == null || phone.isBlank())) {
            return null;
        }
        if (matchesInactiveSupervisor(email, phone)) {
            return null;
        }

        return Supervisor.builder()
                .id(n.getUnitHeadSupervisorId())
                .name(reviewerName != null ? reviewerName : "Unit Head")
                .email(email)
                .phone(phone)
                .status("ACTIVE")
                .build();
    }

    private static String digitsOnly(String raw) {
        if (raw == null || raw.isBlank()) return "";
        String d = raw.replaceAll("\\D+", "");
        if (d.startsWith("0") && d.length() == 10) {
            return "256" + d.substring(1);
        }
        return d;
    }

    private static String firstNonBlank(String a, String b) {
        if (a != null && !a.isBlank()) return a.trim();
        if (b != null && !b.isBlank()) return b.trim();
        return null;
    }

    private List<Supervisor> getActiveSupervisorsByCategory(String targetCategory) {
        List<Supervisor> combined = new ArrayList<>(
                getActiveSupervisors().stream()
                        .filter(s -> {
                            String cat = s.getCategory();
                            boolean isUnitHead = cat != null && ("UNIT_HEAD".equalsIgnoreCase(cat.trim())
                                    || "SUPERVISOR".equalsIgnoreCase(cat.trim())
                                    || "UNIT_SUPERVISOR".equalsIgnoreCase(cat.trim()));
                            String normalized = isUnitHead ? "UNIT_HEAD" : "OVERALL_HEAD";
                            return normalized.equalsIgnoreCase(targetCategory);
                        })
                        .toList()
        );

        List<Supervisor> allSupervisors = supervisorRepository
                .findAllByRecordStatusNotOrderByCreatedAtDesc(RecordStatus.DELETED);
        Set<String> inactiveEmails = new HashSet<>();
        Set<String> inactivePhones = new HashSet<>();
        for (Supervisor s : allSupervisors) {
            if (isInactiveStatus(s.getStatus())) {
                if (s.getEmail() != null && !s.getEmail().isBlank()) {
                    inactiveEmails.add(s.getEmail().trim().toLowerCase(Locale.ROOT));
                }
                String normPhone = normalizeWhatsAppDigits(s.getPhone());
                if (!normPhone.isEmpty()) {
                    inactivePhones.add(normPhone);
                }
            }
        }

        List<UserAccount> activeUsers = userAccountRepository
                .findAllByRecordStatusNotOrderByCreatedAtDesc(RecordStatus.DELETED)
                .stream()
                .filter(u -> !isInactiveStatus(u.getStatus()))
                .toList();

        for (UserAccount u : activeUsers) {
            String uEmail = u.getEmail() != null ? u.getEmail().trim().toLowerCase(Locale.ROOT) : "";
            String uPhone = normalizeWhatsAppDigits(u.getPhone());
            if ((!uEmail.isEmpty() && inactiveEmails.contains(uEmail))
                    || (!uPhone.isEmpty() && inactivePhones.contains(uPhone))) {
                continue;
            }
            String role = u.getRole() != null ? u.getRole().trim() : "";
            boolean matches = ("OVERALL_HEAD".equalsIgnoreCase(targetCategory) && "OVERALL_HEAD".equalsIgnoreCase(role))
                    || ("UNIT_HEAD".equalsIgnoreCase(targetCategory)
                    && ("DEPARTMENT_HEAD".equalsIgnoreCase(role) || "UNIT_HEAD".equalsIgnoreCase(role)));
            if (matches) {
                combined.add(Supervisor.builder()
                        .id(u.getId())
                        .name(u.getFullName())
                        .email(u.getEmail())
                        .phone(u.getPhone())
                        .department(u.getDepartment())
                        .category(targetCategory.toUpperCase(Locale.ROOT))
                        .status("ACTIVE")
                        .build());
            }
        }
        return combined;
    }

    private String buildPdfFilename(OutOfOfficeNotification n) {
        String ref = n.getReferenceNumber() != null ? n.getReferenceNumber() : "OOO-Report";
        String officer = n.getOfficerName() != null
                ? n.getOfficerName().trim().replaceAll("[^A-Za-z0-9]+", "_")
                : "Officer";
        return String.format("Out_Of_Office_Report_%s_%s.pdf", ref, officer);
    }

    private List<Supervisor> getActiveSupervisors() {
        return supervisorRepository.findAllByRecordStatusNotOrderByCreatedAtDesc(RecordStatus.DELETED)
                .stream()
                .filter(s -> !isInactiveStatus(s.getStatus()))
                .toList();
    }

    private boolean isInactiveStatus(String status) {
        if (status == null || status.isBlank()) {
            return false;
        }
        String upper = status.trim().toUpperCase(Locale.ROOT);
        return "INACTIVE".equals(upper)
                || "SUSPENDED".equals(upper)
                || "DISABLED".equals(upper);
    }

    private boolean matchesInactiveSupervisor(String email, String phone) {
        String normEmail = email != null ? email.trim().toLowerCase(Locale.ROOT) : "";
        String normPhone = normalizeWhatsAppDigits(phone);
        if (normEmail.isEmpty() && normPhone.isEmpty()) {
            return false;
        }
        for (Supervisor s : supervisorRepository.findAllByRecordStatusNotOrderByCreatedAtDesc(RecordStatus.DELETED)) {
            if (!isInactiveStatus(s.getStatus())) {
                continue;
            }
            if (!normEmail.isEmpty() && s.getEmail() != null
                    && normEmail.equalsIgnoreCase(s.getEmail().trim())) {
                return true;
            }
            if (!normPhone.isEmpty() && normPhone.equals(normalizeWhatsAppDigits(s.getPhone()))) {
                return true;
            }
        }
        return false;
    }

    private void dispatchToAllSupervisors(List<Supervisor> supervisors,
                                          String emailSubject,
                                          String plainAndWhatsAppText,
                                          String emailHtml,
                                          byte[] pdfAttachmentBytes,
                                          String pdfFilename,
                                          String eventType,
                                          String referenceNumber) {
        dispatchToAllSupervisors(
                supervisors,
                emailSubject,
                plainAndWhatsAppText,
                emailHtml,
                pdfAttachmentBytes,
                pdfFilename,
                eventType,
                referenceNumber,
                metaTemplateName,
                null,
                null,
                null
        );
    }

    private void dispatchToAllSupervisors(List<Supervisor> supervisors,
                                          String emailSubject,
                                          String plainAndWhatsAppText,
                                          String emailHtml,
                                          byte[] pdfAttachmentBytes,
                                          String pdfFilename,
                                          String eventType,
                                          String referenceNumber,
                                          String whatsAppTemplateName,
                                          List<String> headerParams,
                                          List<String> bodyParams,
                                          List<String> buttonParams) {
        log.info("Dispatching {} notifications for {} to {} active supervisor(s) via Email (with PDF '{}') & WhatsApp",
                eventType, referenceNumber, supervisors.size(), pdfFilename);

        CompletableFuture<Void> emailFuture = CompletableFuture.runAsync(() ->
                dispatchEmailToSupervisors(
                        supervisors,
                        emailSubject,
                        plainAndWhatsAppText,
                        emailHtml,
                        pdfAttachmentBytes,
                        pdfFilename,
                        eventType,
                        referenceNumber
                )
        );
        CompletableFuture<Void> whatsAppFuture = CompletableFuture.runAsync(() ->
                dispatchWhatsAppToSupervisors(
                        supervisors,
                        plainAndWhatsAppText,
                        whatsAppTemplateName,
                        headerParams,
                        bodyParams,
                        buttonParams,
                        eventType,
                        referenceNumber
                )
        );
        CompletableFuture.allOf(emailFuture, whatsAppFuture).join();
    }

    private void dispatchEmailToSupervisors(List<Supervisor> supervisors,
                                            String emailSubject,
                                            String plainAndWhatsAppText,
                                            String emailHtml,
                                            byte[] pdfAttachmentBytes,
                                            String pdfFilename,
                                            String eventType,
                                            String referenceNumber) {
        savePdfToLocalOutbox(pdfAttachmentBytes, pdfFilename);
        if (!channelConfigService.isSupervisorChannelActive("EMAIL")) {
            return;
        }
        Set<String> sentEmails = new HashSet<>();
        for (Supervisor sup : supervisors) {
            if (isInactiveStatus(sup.getStatus())) continue;
            if (sup.getEmail() == null || sup.getEmail().isBlank()) continue;
            String supLabel = sup.getName() != null && !sup.getName().isBlank()
                    ? sup.getName()
                    : sup.getEmail();
            String normEmail = sup.getEmail().trim().toLowerCase(Locale.ROOT);
            if (sentEmails.add(normEmail)) {
                try {
                    sendEmailToSupervisor(
                            sup.getEmail().trim(),
                            supLabel,
                            emailSubject,
                            plainAndWhatsAppText,
                            emailHtml,
                            pdfAttachmentBytes,
                            pdfFilename
                    );
                } catch (Exception ex) {
                    log.warn("Email dispatch failed for {} ({}): {}", normEmail, referenceNumber, ex.getMessage());
                }
            }
        }
    }

    private void dispatchWhatsAppToSupervisors(List<Supervisor> supervisors,
                                               String plainAndWhatsAppText,
                                               String templateName,
                                               List<String> headerParams,
                                               List<String> bodyParams,
                                               List<String> buttonParams,
                                               String eventType,
                                               String referenceNumber) {
        if (!channelConfigService.isSupervisorChannelActive("WHATSAPP")) {
            log.info("Skipping WhatsApp dispatch for {} ({}) — WHATSAPP supervisor channel is disabled",
                    referenceNumber, eventType);
            return;
        }
        log.info("Starting WhatsApp dispatch for {} ({}) to {} candidate recipient(s)",
                referenceNumber, eventType, supervisors.size());
        Set<String> sentPhones = new HashSet<>();
        for (Supervisor sup : supervisors) {
            String supLabel = sup.getName() != null && !sup.getName().isBlank()
                    ? sup.getName()
                    : (sup.getEmail() != null && !sup.getEmail().isBlank() ? sup.getEmail() : "Supervisor");
            if (isInactiveStatus(sup.getStatus())) {
                log.info("Skipping WhatsApp notification for inactive supervisor {} ({})", supLabel, referenceNumber);
                continue;
            }
            if (sup.getPhone() == null || sup.getPhone().isBlank()) {
                log.warn("Skipping WhatsApp notification for {} ({}) — no phone number configured",
                        supLabel, referenceNumber);
                continue;
            }
            String normPhone = normalizeWhatsAppDigits(sup.getPhone());
            if (!normPhone.isEmpty() && sentPhones.add(normPhone)) {
                try {
                    Map<String, Object> outcome = sendWhatsAppToSupervisor(
                            sup.getPhone().trim(),
                            supLabel,
                            plainAndWhatsAppText,
                            templateName,
                            headerParams,
                            bodyParams,
                            buttonParams
                    );
                    if (!Boolean.TRUE.equals(outcome.get("delivered"))) {
                        log.warn("WhatsApp notification not delivered to {} ({} / {}): {}",
                                supLabel, normPhone, referenceNumber, outcome.get("detail"));
                    }
                } catch (Exception ex) {
                    log.warn("WhatsApp dispatch failed for {} ({}): {}", normPhone, referenceNumber, ex.getMessage());
                }
            }
        }
    }

    private List<String> buildTemplateBodyParams(OutOfOfficeNotification n, String recipientTitle) {
        String greeting = recipientTitle != null && !recipientTitle.isBlank()
                ? recipientTitle.trim()
                : "Supervisor";
        String designation = resolveOfficerDesignation(n);
        return List.of(
                safe(greeting),
                safe(n.getReferenceNumber()),
                safe(n.getOfficerName()),
                safe(designation),
                safe(n.getDepartment()),
                safe(n.getDutyStation()),
                safe(n.getDestination()),
                safe(n.getHostOrganization()),
                formatDateWithTime(n.getStartDate(), n.getStartTime()),
                formatDateWithTime(n.getEndDate(), n.getEndTime()),
                safe(n.getPurpose()),
                safe(n.getContactPhone())
        );
    }

    private List<String> buildReportBackTemplateBodyParams(OutOfOfficeNotification n, OutOfOfficeReportBack rb) {
        String actionsSummary = (rb.getManagementActions() != null && !rb.getManagementActions().isEmpty())
                ? rb.getManagementActions().stream()
                .map(a -> a.getFollowUpAction() + " (" + a.getResponsibleOfficer() + ")")
                .collect(Collectors.joining("; "))
                : "None recorded";
        String returnDate = rb.getActualReturnDate() != null ? rb.getActualReturnDate().toString() : "N/A";
        String designation = resolveOfficerDesignation(n);
        return List.of(
                sanitizeTemplateParam(safe(n.getOfficerName())),
                sanitizeTemplateParam(safe(n.getReferenceNumber())),
                sanitizeTemplateParam(safe(n.getOfficerName())),
                sanitizeTemplateParam(safe(designation)),
                sanitizeTemplateParam(safe(n.getDutyStation())),
                sanitizeTemplateParam(safe(n.getDestination())),
                sanitizeTemplateParam(safe(n.getHostOrganization())),
                sanitizeTemplateParam(returnDate),
                sanitizeTemplateParam(safe(rb.getStakeholdersMet())),
                sanitizeTemplateParam(safe(rb.getOutstandingIssues())),
                sanitizeTemplateParam(safe(rb.getWhatWasAchieved())),
                sanitizeTemplateParam(actionsSummary)
        );
    }

    /**
     * Resolves the officer's human-readable Designation (e.g. "M&E Officer") instead of
     * a system role code (e.g. "DEPARTMENT_HEAD", "STAFF_OFFICER").
     */
    private String resolveOfficerDesignation(OutOfOfficeNotification n) {
        if (n == null) {
            return "";
        }
        String raw = n.getOfficerRole() != null ? n.getOfficerRole().trim() : "";
        if (!raw.isEmpty() && !isSystemRoleCode(raw)) {
            return raw;
        }
        if (n.getStaffMemberId() != null) {
            StaffMember staff = staffMemberRepository
                    .findByIdAndRecordStatusNot(n.getStaffMemberId(), RecordStatus.DELETED)
                    .orElse(null);
            if (staff != null && staff.getDesignation() != null && !staff.getDesignation().isBlank()) {
                return staff.getDesignation().trim();
            }
            UserAccount user = userAccountRepository
                    .findByIdAndRecordStatusNot(n.getStaffMemberId(), RecordStatus.DELETED)
                    .orElse(null);
            if (user != null && user.getDesignation() != null && !user.getDesignation().isBlank()) {
                return user.getDesignation().trim();
            }
        }
        String officerName = n.getOfficerName() != null ? n.getOfficerName().trim() : "";
        String normPhone = digitsOnly(n.getContactPhone());
        for (UserAccount u : userAccountRepository.findAllByRecordStatusNotOrderByCreatedAtDesc(RecordStatus.DELETED)) {
            boolean idMatch = n.getStaffMemberId() != null && n.getStaffMemberId().equals(u.getStaffId());
            boolean nameMatch = !officerName.isEmpty() && u.getFullName() != null
                    && officerName.equalsIgnoreCase(u.getFullName().trim());
            boolean phoneMatch = normPhone.length() >= 7 && normPhone.equals(digitsOnly(u.getPhone()));
            if ((idMatch || nameMatch || phoneMatch) && u.getDesignation() != null && !u.getDesignation().isBlank()) {
                return u.getDesignation().trim();
            }
        }
        for (StaffMember s : staffMemberRepository.findAllByRecordStatusNotOrderBySurnameAscLastNameAsc(RecordStatus.DELETED)) {
            String full1 = ((s.getSurname() != null ? s.getSurname() : "") + " "
                    + (s.getLastName() != null ? s.getLastName() : "")).trim();
            String full2 = ((s.getLastName() != null ? s.getLastName() : "") + " "
                    + (s.getSurname() != null ? s.getSurname() : "")).trim();
            boolean nameMatch = !officerName.isEmpty()
                    && (officerName.equalsIgnoreCase(full1) || officerName.equalsIgnoreCase(full2));
            boolean phoneMatch = normPhone.length() >= 7 && normPhone.equals(digitsOnly(s.getPhone()));
            if ((nameMatch || phoneMatch) && s.getDesignation() != null && !s.getDesignation().isBlank()) {
                return s.getDesignation().trim();
            }
        }
        return "-";
    }

    private boolean isSystemRoleCode(String value) {
        String upper = value.trim().toUpperCase(Locale.ROOT);
        return "STAFF_OFFICER".equals(upper)
                || "UNIT_HEAD".equals(upper)
                || "DEPARTMENT_HEAD".equals(upper)
                || "OVERALL_HEAD".equals(upper)
                || "ADMIN".equals(upper)
                || "SUPERVISOR".equals(upper)
                || "STAFF".equals(upper);
    }

    private String sanitizeTemplateParam(String value) {
        if (value == null || value.isBlank()) {
            return "N/A";
        }
        return value.replaceAll("[\\r\\n\\t]+", " ")
                .replaceAll(" {2,}", " ")
                .trim();
    }

    private void savePdfToLocalOutbox(byte[] pdfBytes, String pdfFilename) {
        if (pdfBytes == null || pdfBytes.length == 0 || pdfFilename == null) {
            return;
        }
        try {
            Path dir = Paths.get(pdfOutboxDir);
            Files.createDirectories(dir);
            Path target = dir.resolve(pdfFilename);
            Files.write(target, pdfBytes);
            log.info("Saved generated report PDF to local outbox: {}", target);
        } catch (Exception ex) {
            log.debug("Could not write PDF to outbox {}: {}", pdfOutboxDir, ex.getMessage());
        }
    }

    private void sendEmailToSupervisor(String toEmail,
                                       String supervisorName,
                                       String subject,
                                       String plainText,
                                       String htmlBody,
                                       byte[] pdfAttachmentBytes,
                                       String pdfFilename) {
        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (mailSender != null) {
            try {
                MimeMessage mimeMessage = mailSender.createMimeMessage();
                MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, StandardCharsets.UTF_8.name());
                String effectiveFrom = (smtpUsername != null && smtpUsername.contains("@"))
                        ? smtpUsername.trim()
                        : mailFrom;
                helper.setFrom(effectiveFrom, mailFromName);
                helper.setTo(toEmail);
                helper.setSubject(subject);
                helper.setText(plainText, htmlBody);

                if (pdfAttachmentBytes != null && pdfAttachmentBytes.length > 0) {
                    helper.addAttachment(
                            pdfFilename != null ? pdfFilename : "SOOTR_Out_Of_Office_Report.pdf",
                            new ByteArrayResource(pdfAttachmentBytes),
                            "application/pdf"
                    );
                }

                mailSender.send(mimeMessage);
                log.info("Supervisor email notification (with PDF {}) sent to {} ({})",
                        pdfFilename, supervisorName, toEmail);
                return;
            } catch (MailAuthenticationException authEx) {
                log.warn("Direct SMTP authentication failed in stafftrackapi for '{}' -> attempting relay via usersapi /api/v1/users/email/send",
                        smtpUsername);
            } catch (Exception ex) {
                log.warn("Direct SMTP send failed in stafftrackapi for {} ({}): {} -> attempting relay via usersapi",
                        supervisorName, toEmail, ex.getMessage());
            }
        }

        // Fallback: Relay email (with Base64 PDF attachment) through usersapi (/api/v1/users/email/send)
        sendEmailViaUsersApi(toEmail, supervisorName, subject, plainText, htmlBody, pdfAttachmentBytes, pdfFilename);
    }

    @SuppressWarnings("unchecked")
    private void sendEmailViaUsersApi(String toEmail,
                                      String supervisorName,
                                      String subject,
                                      String plainText,
                                      String htmlBody,
                                      byte[] pdfAttachmentBytes,
                                      String pdfFilename) {
        String base = usersApiBaseUrl != null ? usersApiBaseUrl.trim() : "http://localhost:8085";
        if (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        String url = base + "/api/v1/users/email/send";

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("to", toEmail);
        payload.put("subject", subject);
        payload.put("plainText", plainText);
        payload.put("htmlBody", htmlBody);
        payload.put("fromName", mailFromName);
        if (pdfAttachmentBytes != null && pdfAttachmentBytes.length > 0) {
            payload.put("attachmentFilename", pdfFilename != null ? pdfFilename : "SOOTR_Out_Of_Office_Report.pdf");
            payload.put("attachmentContentType", "application/pdf");
            payload.put("attachmentBase64", Base64.getEncoder().encodeToString(pdfAttachmentBytes));
        }

        try {
            Map<String, Object> resp = restClient.post()
                    .uri(url)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(Map.class);
            boolean delivered = resp != null && Boolean.TRUE.equals(resp.get("delivered"));
            if (delivered) {
                log.info("Supervisor email notification (with PDF {}) delivered via usersapi to {} ({})",
                        pdfFilename, supervisorName, toEmail);
            } else {
                String detail = resp != null && resp.get("detail") != null
                        ? String.valueOf(resp.get("detail"))
                        : "SMTP credentials rejected by mail server";
                log.warn("Supervisor email to {} ({}) queued in local outbox ({}/{}): {}",
                        supervisorName, toEmail, pdfOutboxDir, pdfFilename, detail);
            }
        } catch (Exception ex) {
            log.warn("Supervisor email to {} ({}) saved to local outbox ({}/{}) — SMTP / usersapi email relay unavailable: {}",
                    supervisorName, toEmail, pdfOutboxDir, pdfFilename, ex.getMessage());
        }
    }

    @Override
    public Map<String, Object> notifyActiveSupervisorsViaWhatsApp(String customMessage) {
        List<Supervisor> supervisors = getActiveSupervisors();
        List<Map<String, Object>> results = new ArrayList<>();
        int sentCount = 0;

        for (Supervisor sup : supervisors) {
            if (sup.getPhone() == null || sup.getPhone().isBlank()) {
                continue;
            }
            String supLabel = sup.getName() != null && !sup.getName().isBlank()
                    ? sup.getName()
                    : (sup.getEmail() != null && !sup.getEmail().isBlank() ? sup.getEmail() : sup.getPhone());
            Map<String, Object> result = sendWhatsAppToSupervisor(sup.getPhone().trim(), supLabel, customMessage);
            if (Boolean.TRUE.equals(result.get("delivered"))) {
                sentCount++;
            }
            results.add(result);
        }

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("activeSupervisors", supervisors.size());
        summary.put("supervisorsWithPhone", results.size());
        summary.put("deliveredCount", sentCount);
        summary.put("results", results);
        return summary;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> sendWhatsAppToSupervisor(String toPhone,
                                                         String supervisorName,
                                                         String messageText) {
        return sendWhatsAppToSupervisor(toPhone, supervisorName, messageText, metaTemplateName, null, null, null);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> sendWhatsAppToSupervisor(String toPhone,
                                                         String supervisorName,
                                                         String messageText,
                                                         String templateOverride,
                                                         List<String> headerParams,
                                                         List<String> bodyParams,
                                                         List<String> buttonParams) {
        Map<String, Object> outcome = new LinkedHashMap<>();
        outcome.put("supervisor", supervisorName);
        outcome.put("rawPhone", toPhone);

        String recipientDigits = normalizeWhatsAppDigits(toPhone);
        outcome.put("recipient", recipientDigits);
        if (recipientDigits.isEmpty()) {
            log.warn("Skipping WhatsApp notification for supervisor {} — invalid phone '{}'", supervisorName, toPhone);
            outcome.put("delivered", false);
            outcome.put("detail", "Invalid phone number");
            return outcome;
        }

        String resolvedTemplate = templateOverride != null && !templateOverride.isBlank()
                ? templateOverride.trim()
                : (metaTemplateName != null && !metaTemplateName.isBlank()
                ? metaTemplateName.trim()
                : "hello_world");
        String resolvedLang = (overallHeadTemplateName != null
                && overallHeadTemplateName.trim().equalsIgnoreCase(resolvedTemplate)
                && overallHeadLanguageCode != null && !overallHeadLanguageCode.isBlank())
                ? overallHeadLanguageCode.trim()
                : (metaLanguageCode != null && !metaLanguageCode.isBlank()
                ? metaLanguageCode.trim()
                : "en_US");

        // 1. Primary: Dispatch directly to standalone DigitalOcean WhatsApp Relay Service (/api/v1/whatsapp/send)
        if (whatsAppServiceEnabled && whatsAppServiceBaseUrl != null && !whatsAppServiceBaseUrl.isBlank()) {
            String relayUrl = trimSlash(whatsAppServiceBaseUrl) + "/api/v1/whatsapp/send";
            Map<String, Object> relayPayload = new LinkedHashMap<>();
            relayPayload.put("to", recipientDigits);
            relayPayload.put("templateName", resolvedTemplate);
            relayPayload.put("languageCode", resolvedLang);
            if (bodyParams != null && !bodyParams.isEmpty()) {
                relayPayload.put("templateParameters", bodyParams);
            }
            if (headerParams != null && !headerParams.isEmpty()) {
                relayPayload.put("headerParameters", headerParams);
            }
            if (buttonParams != null && !buttonParams.isEmpty()) {
                relayPayload.put("buttonParameters", buttonParams);
            }
            if (messageText != null && !messageText.isBlank()) {
                relayPayload.put("message", messageText);
            }
            relayPayload.put("previewUrl", false);

            try {
                RestClient.RequestBodySpec reqSpec = restClient.post()
                        .uri(relayUrl)
                        .contentType(MediaType.APPLICATION_JSON);
                if (whatsAppServiceApiKey != null && !whatsAppServiceApiKey.isBlank()) {
                    reqSpec.header("X-API-Key", whatsAppServiceApiKey.trim());
                }
                Map<String, Object> relayResp = reqSpec.body(relayPayload).retrieve().body(Map.class);
                if (relayResp != null && Boolean.TRUE.equals(relayResp.get("delivered"))) {
                    log.info("Supervisor WhatsApp notification delivered via DigitalOcean Relay ({}) to {} ({})",
                            relayUrl, supervisorName, recipientDigits);
                    outcome.put("delivered", true);
                    outcome.put("provider", relayResp.getOrDefault("provider", "DIGITALOCEAN_RELAY"));
                    outcome.put("messageId", relayResp.get("messageId"));
                    outcome.put("via", "whatsappapi-relay");
                    return outcome;
                }
                log.debug("DigitalOcean WhatsApp Relay returned simulated/not-delivered for {}; checking fallback",
                        recipientDigits);
            } catch (Exception ex) {
                log.warn("DigitalOcean WhatsApp Relay ({}) unreachable for {} ({}): {} -> falling back to usersapi",
                        relayUrl, supervisorName, recipientDigits, ex.getMessage());
            }
        }

        // 2. Secondary: Dispatch via usersapi (/api/v1/users/whatsapp/send)
        String base = usersApiBaseUrl != null ? usersApiBaseUrl.trim() : "http://localhost:8085";
        if (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        String url = base + "/api/v1/users/whatsapp/send";

        Map<String, Object> usersApiPayload = new LinkedHashMap<>();
        usersApiPayload.put("to", recipientDigits);
        usersApiPayload.put("templateName", resolvedTemplate);
        usersApiPayload.put("languageCode", resolvedLang);
        if (messageText != null && !messageText.isBlank()) {
            usersApiPayload.put("message", messageText);
        }
        usersApiPayload.put("previewUrl", false);

        try {
            Map<String, Object> resp = restClient.post()
                    .uri(url)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(usersApiPayload)
                    .retrieve()
                    .body(Map.class);
            boolean delivered = resp != null && Boolean.TRUE.equals(resp.get("delivered"));
            if (delivered) {
                log.info("Supervisor WhatsApp notification delivered via usersapi to {} ({})",
                        supervisorName, recipientDigits);
                outcome.put("delivered", true);
                outcome.put("provider", resp.getOrDefault("provider", "META"));
                outcome.put("messageId", resp.get("messageId"));
                outcome.put("via", "usersapi");
                return outcome;
            }
            log.debug("usersapi WhatsApp response was simulated/not-delivered for {}; falling back to direct Meta Cloud API",
                    recipientDigits);
        } catch (Exception ex) {
            log.debug("usersapi WhatsApp endpoint unavailable ({}); falling back to direct Meta Cloud API for {}",
                    ex.getMessage(), recipientDigits);
        }

        // 2. Direct Meta WhatsApp Cloud API (https://graph.facebook.com/v25.0/1524050800784384/messages)
        if (!metaWhatsAppEnabled || metaAccessToken == null || metaAccessToken.isBlank()
                || metaPhoneNumberId == null || metaPhoneNumberId.isBlank()) {
            log.warn("Meta WhatsApp Cloud API credentials not configured for supervisor {} ({})",
                    supervisorName, recipientDigits);
            outcome.put("delivered", false);
            outcome.put("detail", "Meta WhatsApp Cloud API credentials not configured");
            return outcome;
        }

        String metaUrl = String.format("%s/%s/%s/messages",
                trimSlash(metaBaseUrl),
                metaApiVersion.trim(),
                metaPhoneNumberId.trim());

        Map<String, Object> templatePayload = new LinkedHashMap<>();
        templatePayload.put("messaging_product", "whatsapp");
        templatePayload.put("to", recipientDigits);
        templatePayload.put("type", "template");
        templatePayload.put("template", Map.of(
                "name", resolvedTemplate,
                "language", Map.of("code", resolvedLang)
        ));

        try {
            Map<String, Object> metaResp = restClient.post()
                    .uri(metaUrl)
                    .header("Authorization", "Bearer " + metaAccessToken.trim())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(templatePayload)
                    .retrieve()
                    .body(Map.class);

            String messageId = null;
            if (metaResp != null && metaResp.get("messages") instanceof List<?> msgs && !msgs.isEmpty()
                    && msgs.get(0) instanceof Map<?, ?> firstMsg && firstMsg.get("id") != null) {
                messageId = String.valueOf(firstMsg.get("id"));
            }

            log.info("Supervisor WhatsApp template ('{}') sent via Meta Cloud API to {} ({}, messageId={})",
                    resolvedTemplate, supervisorName, recipientDigits, messageId);

            // Also send the detailed Out-of-Office / Report-Back text summary if a 24h customer window is open
            if (messageText != null && !messageText.isBlank()) {
                Map<String, Object> textPayload = new LinkedHashMap<>();
                textPayload.put("messaging_product", "whatsapp");
                textPayload.put("to", recipientDigits);
                textPayload.put("type", "text");
                textPayload.put("text", Map.of("preview_url", false, "body", messageText));
                try {
                    restClient.post()
                            .uri(metaUrl)
                            .header("Authorization", "Bearer " + metaAccessToken.trim())
                            .contentType(MediaType.APPLICATION_JSON)
                            .body(textPayload)
                            .retrieve()
                            .toBodilessEntity();
                } catch (Exception ignored) {
                    // Template already delivered; free-form text succeeds when 24h reply window is active
                }
            }

            outcome.put("delivered", true);
            outcome.put("provider", "META");
            outcome.put("template", resolvedTemplate);
            outcome.put("messageId", messageId);
            outcome.put("via", "meta-direct");
            return outcome;
        } catch (Exception ex) {
            log.error("Failed to send Meta WhatsApp notification to supervisor {} ({}): {}",
                    supervisorName, recipientDigits, ex.getMessage());
            outcome.put("delivered", false);
            outcome.put("detail", ex.getMessage());
            return outcome;
        }
    }

    private String normalizeWhatsAppDigits(String rawPhone) {
        if (rawPhone == null || rawPhone.isBlank()) {
            return "";
        }
        String digits = rawPhone.replaceAll("\\D", "");
        if (digits.isEmpty()) {
            return "";
        }
        if (digits.startsWith("00")) {
            digits = digits.substring(2);
        } else if (digits.startsWith("0") && digits.length() == 10) {
            digits = "256" + digits.substring(1);
        } else if (digits.length() == 9 && digits.startsWith("7")) {
            digits = "256" + digits;
        }
        return digits;
    }

    // ------------------------------------------------------------------ Message Builders

    private String formatOtherAttendingStaffNames(OutOfOfficeNotification n) {
        if (!n.isAttendingWithOthers() || n.getAttendingOfficers() == null || n.getAttendingOfficers().isEmpty()) {
            return "";
        }
        return n.getAttendingOfficers().stream()
                .filter(ao -> ao.getName() != null && !ao.getName().isBlank())
                .map(ao -> {
                    String name = ao.getName().trim();
                    String desig = ao.getDesignation() != null && !ao.getDesignation().isBlank()
                            ? " (" + ao.getDesignation().trim() + ")"
                            : "";
                    return name + desig;
                })
                .collect(Collectors.joining(", "));
    }

    private String buildOtherAttendingStaffHtmlRow(OutOfOfficeNotification n) {
        String otherStaff = formatOtherAttendingStaffNames(n);
        if (otherStaff.isEmpty()) {
            return "";
        }
        return """
                              <tr>
                                <td style="border:1px solid #e2e8f0;background:#f8fafc;font-weight:bold;">Other Staff Attending</td>
                                <td style="border:1px solid #e2e8f0;">%s</td>
                              </tr>
                """.formatted(esc(otherStaff));
    }

    private String buildUnitHeadReviewWhatsAppText(OutOfOfficeNotification n) {
        String viewUrl = String.format("%s/out-of-office/%s/view-report",
                trimSlash(portalBaseUrl), n.getId());
        String otherStaff = formatOtherAttendingStaffNames(n);
        String otherStaffLine = !otherStaff.isEmpty() ? "\nOther Staff Attending: " + otherStaff : "";
        return """
                *Staff Out-of-Office Notification (%s)*
                Unit Head: *%s*
                Staff name: *%s* (%s)%s
                Department / Station: %s · %s
                Engagement: %s
                Destination: *%s*
                Host / Organizer: %s
                Dates: %s to %s
                Purpose: %s
                Field Phone: %s
                Out-of-Office Notification has been submitted for your review.
                Accept: %s
                Reject: %s
                View Notification: %s
                """.formatted(
                safe(n.getReferenceNumber()),
                safe(n.getUnitHeadName()),
                safe(n.getOfficerName()),
                safe(n.getOfficerRole()),
                otherStaffLine,
                safe(n.getDepartment()),
                safe(n.getDutyStation()),
                n.getEngagementType() != null ? n.getEngagementType().name() : "FIELD_ASSIGNMENT",
                safe(n.getDestination()),
                safe(n.getHostOrganization()),
                formatDateWithTime(n.getStartDate(), n.getStartTime()),
                formatDateWithTime(n.getEndDate(), n.getEndTime()),
                safe(n.getPurpose()),
                safe(n.getContactPhone()),
                String.format("%s/out-of-office/%s/email-action?decision=accept", trimSlash(portalBaseUrl), n.getId()),
                String.format("%s/out-of-office/%s/reject", trimSlash(portalBaseUrl), n.getId()),
                viewUrl
        ).trim();
    }

    private String buildUnitHeadReviewEmailHtml(OutOfOfficeNotification n) {
        String base = trimSlash(portalBaseUrl);
        String acceptUrl = String.format("%s/out-of-office/%s/email-action?decision=accept", base, n.getId());
        String rejectUrl = String.format("%s/out-of-office/%s/reject", base, n.getId());
        String viewUrl = String.format("%s/out-of-office/%s/view-report", base, n.getId());
        String otherStaffRow = buildOtherAttendingStaffHtmlRow(n);
        return """
                <!DOCTYPE html>
                <html>
                <body style="margin:0;padding:0;background:#f4f6f8;font-family:Arial,Helvetica,sans-serif;color:#0f172a;">
                  <table width="100%%" cellpadding="0" cellspacing="0" style="padding:24px 0;">
                    <tr><td align="center">
                      <table width="600" cellpadding="0" cellspacing="0"
                             style="background:#ffffff;border-radius:12px;border:1px solid #cbd5e1;overflow:hidden;">
                        <tr>
                          <td style="background:#005eb8;color:#ffffff;padding:18px 24px;">
                            <div style="font-size:12px;font-weight:bold;text-transform:uppercase;letter-spacing:1px;opacity:0.9;">
                              Department of Refugees
                            </div>
                            <div style="font-size:18px;font-weight:bold;margin-top:4px;">
                              Staff Out-of-Office Notification (%s)
                            </div>
                          </td>
                        </tr>
                        <tr>
                          <td style="padding:24px;">
                            <p style="margin:0 0 12px;font-size:14px;color:#334155;">
                              Dear <strong>%s</strong>, Out-of-Office Notification has been submitted for your review.
                            </p>
                            <table width="100%%" cellpadding="8" cellspacing="0" style="border-collapse:collapse;font-size:13px;">
                              <tr>
                                <td style="border:1px solid #e2e8f0;background:#f8fafc;font-weight:bold;width:34%%;">Reference No.</td>
                                <td style="border:1px solid #e2e8f0;">%s</td>
                              </tr>
                              <tr>
                                <td style="border:1px solid #e2e8f0;background:#f8fafc;font-weight:bold;">Staff name</td>
                                <td style="border:1px solid #e2e8f0;"><strong>%s</strong> (%s)</td>
                              </tr>
                              %s<tr>
                                <td style="border:1px solid #e2e8f0;background:#f8fafc;font-weight:bold;">Department &amp; Station</td>
                                <td style="border:1px solid #e2e8f0;">%s · %s</td>
                              </tr>
                              <tr>
                                <td style="border:1px solid #e2e8f0;background:#f8fafc;font-weight:bold;">Destination &amp; Host</td>
                                <td style="border:1px solid #e2e8f0;"><strong>%s</strong> — %s</td>
                              </tr>
                              <tr>
                                <td style="border:1px solid #e2e8f0;background:#f8fafc;font-weight:bold;">Scheduled Dates</td>
                                <td style="border:1px solid #e2e8f0;">%s → %s</td>
                              </tr>
                              <tr>
                                <td style="border:1px solid #e2e8f0;background:#f8fafc;font-weight:bold;">Purpose</td>
                                <td style="border:1px solid #e2e8f0;">%s</td>
                              </tr>
                              <tr>
                                <td style="border:1px solid #e2e8f0;background:#f8fafc;font-weight:bold;">Contact Phone</td>
                                <td style="border:1px solid #e2e8f0;">%s</td>
                              </tr>
                            </table>
                            <div style="margin-top:20px;">
                              <a href="%s" style="display:inline-block;background:#15803d;color:#ffffff;text-decoration:none;padding:10px 22px;border-radius:6px;font-size:13px;font-weight:bold;margin-right:10px;margin-bottom:8px;">
                                &#10003; Accept
                              </a>
                              <a href="%s" style="display:inline-block;background:#dc2626;color:#ffffff;text-decoration:none;padding:10px 22px;border-radius:6px;font-size:13px;font-weight:bold;margin-right:10px;margin-bottom:8px;">
                                &#10005; Reject
                              </a>
                              <a href="%s" style="display:inline-block;background:#f1f5f9;color:#0f172a;border:1px solid #cbd5e1;text-decoration:none;padding:9px 16px;border-radius:6px;font-size:13px;font-weight:bold;margin-bottom:8px;">
                                View Notification
                              </a>
                            </div>
                          </td>
                        </tr>
                      </table>
                    </td></tr>
                  </table>
                </body>
                </html>
                """.formatted(
                esc(n.getReferenceNumber()),
                esc(n.getUnitHeadName() != null && !n.getUnitHeadName().isBlank() ? n.getUnitHeadName() : "Unit Head"),
                esc(n.getReferenceNumber()),
                esc(n.getOfficerName()),
                esc(n.getOfficerRole()),
                otherStaffRow,
                esc(n.getDepartment()),
                esc(n.getDutyStation()),
                esc(n.getDestination()),
                esc(n.getHostOrganization()),
                esc(formatDateWithTime(n.getStartDate(), n.getStartTime())),
                esc(formatDateWithTime(n.getEndDate(), n.getEndTime())),
                esc(n.getPurpose()),
                esc(n.getContactPhone()),
                esc(acceptUrl),
                esc(rejectUrl),
                esc(viewUrl)
        );
    }

    private String buildOverallHeadFyiWhatsAppText(OutOfOfficeNotification n) {
        String viewUrl = String.format("%s/out-of-office/%s/view-report",
                trimSlash(portalBaseUrl), n.getId());
        String otherStaff = formatOtherAttendingStaffNames(n);
        String otherStaffLine = !otherStaff.isEmpty() ? "\nOther Staff Attending: " + otherStaff : "";
        String unitHeadReviewer = firstNonBlank(n.getUnitHeadReviewedBy(), n.getUnitHeadName());
        String commentLine = n.getUnitHeadComment() != null && !n.getUnitHeadComment().isBlank()
                ? "\nUnit Head Note: " + n.getUnitHeadComment().trim()
                : "";
        return """
                *Staff Out-of-Office Notification (%s)*
                Staff name: *%s* (%s)%s
                Department / Station: %s · %s
                Engagement: %s
                Destination: *%s*
                Host / Organizer: %s
                Dates: %s to %s
                Purpose: %s
                Field Phone: %s
                Accepted by Unit Head: *%s*%s
                This Staff Out-of-Office Notification for your information.
                View Notification: %s
                """.formatted(
                safe(n.getReferenceNumber()),
                safe(n.getOfficerName()),
                safe(n.getOfficerRole()),
                otherStaffLine,
                safe(n.getDepartment()),
                safe(n.getDutyStation()),
                n.getEngagementType() != null ? n.getEngagementType().name() : "FIELD_ASSIGNMENT",
                safe(n.getDestination()),
                safe(n.getHostOrganization()),
                formatDateWithTime(n.getStartDate(), n.getStartTime()),
                formatDateWithTime(n.getEndDate(), n.getEndTime()),
                safe(n.getPurpose()),
                safe(n.getContactPhone()),
                safe(unitHeadReviewer),
                commentLine,
                viewUrl
        ).trim();
    }

    private String buildOverallHeadFyiEmailHtml(OutOfOfficeNotification n) {
        String viewUrl = String.format("%s/out-of-office/%s/view-report",
                trimSlash(portalBaseUrl), n.getId());
        String otherStaffRow = buildOtherAttendingStaffHtmlRow(n);
        String unitHeadReviewer = firstNonBlank(n.getUnitHeadReviewedBy(), n.getUnitHeadName());
        String commentSuffix = n.getUnitHeadComment() != null && !n.getUnitHeadComment().isBlank()
                ? " — <em>" + esc(n.getUnitHeadComment()) + "</em>"
                : "";
        return """
                <!DOCTYPE html>
                <html>
                <body style="margin:0;padding:0;background:#f4f6f8;font-family:Arial,Helvetica,sans-serif;color:#0f172a;">
                  <table width="100%%" cellpadding="0" cellspacing="0" style="padding:24px 0;">
                    <tr><td align="center">
                      <table width="600" cellpadding="0" cellspacing="0"
                             style="background:#ffffff;border-radius:12px;border:1px solid #cbd5e1;overflow:hidden;">
                        <tr>
                          <td style="background:#005eb8;color:#ffffff;padding:18px 24px;">
                            <div style="font-size:12px;font-weight:bold;text-transform:uppercase;letter-spacing:1px;opacity:0.9;">
                              Department of Refugees
                            </div>
                            <div style="font-size:18px;font-weight:bold;margin-top:4px;">
                              Staff Out-of-Office Notification (%s)
                            </div>
                          </td>
                        </tr>
                        <tr>
                          <td style="padding:24px;">
                            <p style="margin:0 0 14px;font-size:14px;color:#334155;">
                              This Staff Out-of-Office Notification for your information.
                            </p>
                            <table width="100%%" cellpadding="8" cellspacing="0" style="border-collapse:collapse;font-size:13px;">
                              <tr>
                                <td style="border:1px solid #e2e8f0;background:#f8fafc;font-weight:bold;width:34%%;">Reference No.</td>
                                <td style="border:1px solid #e2e8f0;">%s</td>
                              </tr>
                              <tr>
                                <td style="border:1px solid #e2e8f0;background:#f8fafc;font-weight:bold;">Staff name</td>
                                <td style="border:1px solid #e2e8f0;"><strong>%s</strong> (%s)</td>
                              </tr>
                              %s<tr>
                                <td style="border:1px solid #e2e8f0;background:#f8fafc;font-weight:bold;">Department &amp; Station</td>
                                <td style="border:1px solid #e2e8f0;">%s · %s</td>
                              </tr>
                              <tr>
                                <td style="border:1px solid #e2e8f0;background:#f8fafc;font-weight:bold;">Destination &amp; Host</td>
                                <td style="border:1px solid #e2e8f0;"><strong>%s</strong> — %s</td>
                              </tr>
                              <tr>
                                <td style="border:1px solid #e2e8f0;background:#f8fafc;font-weight:bold;">Scheduled Dates</td>
                                <td style="border:1px solid #e2e8f0;">%s → %s</td>
                              </tr>
                              <tr>
                                <td style="border:1px solid #e2e8f0;background:#f8fafc;font-weight:bold;">Purpose</td>
                                <td style="border:1px solid #e2e8f0;">%s</td>
                              </tr>
                              <tr>
                                <td style="border:1px solid #e2e8f0;background:#f8fafc;font-weight:bold;">Accepted by Unit Head</td>
                                <td style="border:1px solid #e2e8f0;"><strong>%s</strong>%s</td>
                              </tr>
                            </table>
                            <div style="margin-top:20px;">
                              <a href="%s" style="display:inline-block;background:#005eb8;color:#ffffff;text-decoration:none;padding:10px 18px;border-radius:6px;font-size:13px;font-weight:bold;">
                                View Notification
                              </a>
                            </div>
                          </td>
                        </tr>
                      </table>
                    </td></tr>
                  </table>
                </body>
                </html>
                """.formatted(
                esc(n.getReferenceNumber()),
                esc(n.getReferenceNumber()),
                esc(n.getOfficerName()),
                esc(n.getOfficerRole()),
                otherStaffRow,
                esc(n.getDepartment()),
                esc(n.getDutyStation()),
                esc(n.getDestination()),
                esc(n.getHostOrganization()),
                esc(formatDateWithTime(n.getStartDate(), n.getStartTime())),
                esc(formatDateWithTime(n.getEndDate(), n.getEndTime())),
                esc(n.getPurpose()),
                esc(unitHeadReviewer),
                commentSuffix,
                esc(viewUrl)
        );
    }

    private String buildCreatedWhatsAppText(OutOfOfficeNotification n) {
        String viewUrl = String.format("%s/out-of-office/%s/view-report",
                trimSlash(portalBaseUrl), n.getId());
        String otherStaff = formatOtherAttendingStaffNames(n);
        String otherStaffLine = !otherStaff.isEmpty() ? "\nOther Staff Attending: " + otherStaff : "";
        return """
                *Staff Out-of-Office Notification (%s)*
                Staff name: *%s* (%s)%s
                Department / Station: %s · %s
                Engagement: %s
                Destination: *%s*
                Host / Organizer: %s
                Dates: %s to %s
                Purpose: %s
                Field Phone: %s
                This Staff Out-of-Office Notification for your information.
                View Notification: %s
                """.formatted(
                safe(n.getReferenceNumber()),
                safe(n.getOfficerName()),
                safe(n.getOfficerRole()),
                otherStaffLine,
                safe(n.getDepartment()),
                safe(n.getDutyStation()),
                n.getEngagementType() != null ? n.getEngagementType().name() : "FIELD_ASSIGNMENT",
                safe(n.getDestination()),
                safe(n.getHostOrganization()),
                formatDateWithTime(n.getStartDate(), n.getStartTime()),
                formatDateWithTime(n.getEndDate(), n.getEndTime()),
                safe(n.getPurpose()),
                safe(n.getContactPhone()),
                viewUrl
        ).trim();
    }

    private String buildCreatedEmailHtml(OutOfOfficeNotification n) {
        String viewUrl = String.format("%s/out-of-office/%s/view-report",
                trimSlash(portalBaseUrl), n.getId());
        String otherStaffRow = buildOtherAttendingStaffHtmlRow(n);
        return """
                <!DOCTYPE html>
                <html>
                <body style="margin:0;padding:0;background:#f4f6f8;font-family:Arial,Helvetica,sans-serif;color:#0f172a;">
                  <table width="100%%" cellpadding="0" cellspacing="0" style="padding:24px 0;">
                    <tr><td align="center">
                      <table width="600" cellpadding="0" cellspacing="0"
                             style="background:#ffffff;border-radius:12px;border:1px solid #cbd5e1;overflow:hidden;">
                        <tr>
                          <td style="background:#005eb8;color:#ffffff;padding:18px 24px;">
                            <div style="font-size:12px;font-weight:bold;text-transform:uppercase;letter-spacing:1px;opacity:0.9;">
                              Department of Refugees
                            </div>
                            <div style="font-size:18px;font-weight:bold;margin-top:4px;">
                              Staff Out-of-Office Notification (%s)
                            </div>
                          </td>
                        </tr>
                        <tr>
                          <td style="padding:24px;">
                            <p style="margin:0 0 16px;font-size:14px;color:#334155;">
                              This Staff Out-of-Office Notification for your information.
                            </p>
                            <table width="100%%" cellpadding="8" cellspacing="0" style="border-collapse:collapse;font-size:13px;">
                              <tr>
                                <td style="border:1px solid #e2e8f0;background:#f8fafc;font-weight:bold;width:34%%;">Reference No.</td>
                                <td style="border:1px solid #e2e8f0;">%s</td>
                              </tr>
                              <tr>
                                <td style="border:1px solid #e2e8f0;background:#f8fafc;font-weight:bold;">Staff name</td>
                                <td style="border:1px solid #e2e8f0;"><strong>%s</strong> (%s)</td>
                              </tr>
                              %s<tr>
                                <td style="border:1px solid #e2e8f0;background:#f8fafc;font-weight:bold;">Department &amp; Station</td>
                                <td style="border:1px solid #e2e8f0;">%s · %s</td>
                              </tr>
                              <tr>
                                <td style="border:1px solid #e2e8f0;background:#f8fafc;font-weight:bold;">Destination &amp; Host</td>
                                <td style="border:1px solid #e2e8f0;"><strong>%s</strong> — %s</td>
                              </tr>
                              <tr>
                                <td style="border:1px solid #e2e8f0;background:#f8fafc;font-weight:bold;">Scheduled Dates</td>
                                <td style="border:1px solid #e2e8f0;">%s → %s</td>
                              </tr>
                              <tr>
                                <td style="border:1px solid #e2e8f0;background:#f8fafc;font-weight:bold;">Purpose</td>
                                <td style="border:1px solid #e2e8f0;">%s</td>
                              </tr>
                              <tr>
                                <td style="border:1px solid #e2e8f0;background:#f8fafc;font-weight:bold;">Contact Phone</td>
                                <td style="border:1px solid #e2e8f0;">%s</td>
                              </tr>
                            </table>
                            <div style="margin-top:20px;">
                              <a href="%s" style="display:inline-block;background:#005eb8;color:#ffffff;text-decoration:none;padding:10px 18px;border-radius:6px;font-size:13px;font-weight:bold;">
                                View Notification
                              </a>
                            </div>
                          </td>
                        </tr>
                      </table>
                    </td></tr>
                  </table>
                </body>
                </html>
                """.formatted(
                esc(n.getReferenceNumber()),
                esc(n.getReferenceNumber()),
                esc(n.getOfficerName()),
                esc(n.getOfficerRole()),
                otherStaffRow,
                esc(n.getDepartment()),
                esc(n.getDutyStation()),
                esc(n.getDestination()),
                esc(n.getHostOrganization()),
                esc(formatDateWithTime(n.getStartDate(), n.getStartTime())),
                esc(formatDateWithTime(n.getEndDate(), n.getEndTime())),
                esc(n.getPurpose()),
                esc(n.getContactPhone()),
                esc(viewUrl)
        );
    }

    private String buildReportBackWhatsAppText(OutOfOfficeNotification n, OutOfOfficeReportBack rb) {
        String viewUrl = String.format("%s/out-of-office/%s/view-report",
                trimSlash(portalBaseUrl), n.getId());
        String actionsSummary = (rb.getManagementActions() != null && !rb.getManagementActions().isEmpty())
                ? rb.getManagementActions().stream()
                .map(a -> a.getFollowUpAction() + " (" + a.getResponsibleOfficer() + ")")
                .collect(Collectors.joining("; "))
                : "None";
        String otherStaff = formatOtherAttendingStaffNames(n);
        String otherStaffLine = !otherStaff.isEmpty() ? "\nOther Staff Attending: " + otherStaff : "";

        return """
                *Staff Out-of-Office Tracker · Back to Office Report (%s)*
                Staff name: *%s* (%s · %s)%s
                Destination: *%s* (%s)
                Actual Return Date: %s
                Stakeholders Met: %s
                Key Issues / Matters Discussed: %s
                Achievements / Outcomes: %s
                Management Actions: %s
                Attachments: %d file(s)
                View Notification: %s
                """.formatted(
                safe(n.getReferenceNumber()),
                safe(n.getOfficerName()),
                safe(n.getOfficerRole()),
                safe(n.getDutyStation()),
                otherStaffLine,
                safe(n.getDestination()),
                safe(n.getHostOrganization()),
                rb.getActualReturnDate(),
                safe(rb.getStakeholdersMet()),
                safe(rb.getOutstandingIssues()),
                safe(rb.getWhatWasAchieved()),
                actionsSummary,
                rb.getAttachments() != null ? rb.getAttachments().size() : 0,
                viewUrl
        ).trim();
    }

    private String buildReportBackEmailHtml(OutOfOfficeNotification n, OutOfOfficeReportBack rb) {
        String viewUrl = String.format("%s/out-of-office/%s/view-report",
                trimSlash(portalBaseUrl), n.getId());
        String otherStaffRow = buildOtherAttendingStaffHtmlRow(n);

        StringBuilder actionsHtml = new StringBuilder();
        if (rb.getManagementActions() != null && !rb.getManagementActions().isEmpty()) {
            for (ReportBackManagementAction ma : rb.getManagementActions()) {
                actionsHtml.append("<li><strong>")
                        .append(esc(ma.getFollowUpAction()))
                        .append("</strong> — ")
                        .append(esc(ma.getResponsibleOfficer()))
                        .append(ma.getTargetDate() != null ? " (Target: " + esc(ma.getTargetDate().toString()) + ")" : "")
                        .append("</li>");
            }
        } else {
            actionsHtml.append("<li>None recorded</li>");
        }

        return """
                <!DOCTYPE html>
                <html>
                <body style="margin:0;padding:0;background:#f4f6f8;font-family:Arial,Helvetica,sans-serif;color:#0f172a;">
                  <table width="100%%" cellpadding="0" cellspacing="0" style="padding:24px 0;">
                    <tr><td align="center">
                      <table width="600" cellpadding="0" cellspacing="0"
                             style="background:#ffffff;border-radius:12px;border:1px solid #cbd5e1;overflow:hidden;">
                        <tr>
                          <td style="background:#0f766e;color:#ffffff;padding:18px 24px;">
                            <div style="font-size:12px;font-weight:bold;text-transform:uppercase;letter-spacing:1px;opacity:0.9;">
                              Department of Refugees
                            </div>
                            <div style="font-size:18px;font-weight:bold;margin-top:4px;">
                              Back to office report
                            </div>
                          </td>
                        </tr>
                        <tr>
                          <td style="padding:24px;">
                            <p style="margin:0 0 16px;font-size:14px;color:#334155;">
                              <strong>%s</strong> has submitted their Back to office report:
                            </p>
                            <table width="100%%" cellpadding="8" cellspacing="0" style="border-collapse:collapse;font-size:13px;">
                              <tr>
                                <td style="border:1px solid #e2e8f0;background:#f8fafc;font-weight:bold;width:34%%;">Reference No.</td>
                                <td style="border:1px solid #e2e8f0;">%s</td>
                              </tr>
                              <tr>
                                <td style="border:1px solid #e2e8f0;background:#f8fafc;font-weight:bold;">Staff name</td>
                                <td style="border:1px solid #e2e8f0;"><strong>%s</strong> (%s · %s)</td>
                              </tr>
                              %s<tr>
                                <td style="border:1px solid #e2e8f0;background:#f8fafc;font-weight:bold;">Destination &amp; Host</td>
                                <td style="border:1px solid #e2e8f0;"><strong>%s</strong> — %s</td>
                              </tr>
                              <tr>
                                <td style="border:1px solid #e2e8f0;background:#f8fafc;font-weight:bold;">Actual Return Date</td>
                                <td style="border:1px solid #e2e8f0;">%s</td>
                              </tr>
                              <tr>
                                <td style="border:1px solid #e2e8f0;background:#f8fafc;font-weight:bold;">Stakeholders Met</td>
                                <td style="border:1px solid #e2e8f0;">%s</td>
                              </tr>
                              <tr>
                                <td style="border:1px solid #e2e8f0;background:#f8fafc;font-weight:bold;">Key Issues Discussed</td>
                                <td style="border:1px solid #e2e8f0;">%s</td>
                              </tr>
                              <tr>
                                <td style="border:1px solid #e2e8f0;background:#f8fafc;font-weight:bold;">Deliverables Achieved</td>
                                <td style="border:1px solid #e2e8f0;">%s</td>
                              </tr>
                              <tr>
                                <td style="border:1px solid #e2e8f0;background:#f8fafc;font-weight:bold;">Management Actions</td>
                                <td style="border:1px solid #e2e8f0;"><ul style="margin:0;padding-left:18px;">%s</ul></td>
                              </tr>
                              <tr>
                                <td style="border:1px solid #e2e8f0;background:#f8fafc;font-weight:bold;">Field Photos or PDF report</td>
                                <td style="border:1px solid #e2e8f0;">%d file(s) attached</td>
                              </tr>
                            </table>
                            <div style="margin-top:20px;">
                              <a href="%s" style="display:inline-block;background:#0f766e;color:#ffffff;text-decoration:none;padding:10px 18px;border-radius:6px;font-size:13px;font-weight:bold;">
                                View Notification
                              </a>
                            </div>
                          </td>
                        </tr>
                      </table>
                    </td></tr>
                  </table>
                </body>
                </html>
                """.formatted(
                esc(n.getOfficerName()),
                esc(n.getReferenceNumber()),
                esc(n.getOfficerName()),
                esc(n.getOfficerRole()),
                esc(n.getDutyStation()),
                otherStaffRow,
                esc(n.getDestination()),
                esc(n.getHostOrganization()),
                esc(String.valueOf(rb.getActualReturnDate())),
                esc(rb.getStakeholdersMet()),
                esc(rb.getOutstandingIssues()),
                esc(rb.getWhatWasAchieved()),
                actionsHtml.toString(),
                rb.getAttachments() != null ? rb.getAttachments().size() : 0,
                esc(viewUrl)
        );
    }

    private String buildOfficerDecisionWhatsAppText(OutOfOfficeNotification n, boolean accepted) {
        String viewUrl = String.format("%s/out-of-office/%s/view-report",
                trimSlash(portalBaseUrl), n.getId());
        String reviewer = firstNonBlank(n.getUnitHeadReviewedBy(), firstNonBlank(n.getUnitHeadName(), "Unit Head"));
        String decisionLabel = accepted ? "ACCEPTED" : "REJECTED";
        String commentLine = n.getUnitHeadComment() != null && !n.getUnitHeadComment().isBlank()
                ? "\nSupervisor Comment: " + n.getUnitHeadComment().trim()
                : "";

        return """
                *Out-of-Office Notification %s (%s)*
                Dear *%s*, your Out-of-Office Notification has been *%s* by *%s*.%s
                Destination: *%s* (%s)
                Scheduled Dates: %s to %s
                Purpose: %s
                View Notification: %s
                """.formatted(
                decisionLabel,
                safe(n.getReferenceNumber()),
                safe(n.getOfficerName()),
                accepted ? "accepted" : "rejected",
                safe(reviewer),
                commentLine,
                safe(n.getDestination()),
                safe(n.getHostOrganization()),
                formatDateWithTime(n.getStartDate(), n.getStartTime()),
                formatDateWithTime(n.getEndDate(), n.getEndTime()),
                safe(n.getPurpose()),
                viewUrl
        ).trim();
    }

    private String buildOfficerDecisionEmailHtml(OutOfOfficeNotification n, boolean accepted) {
        String viewUrl = String.format("%s/out-of-office/%s/view-report",
                trimSlash(portalBaseUrl), n.getId());
        String reviewer = firstNonBlank(n.getUnitHeadReviewedBy(), firstNonBlank(n.getUnitHeadName(), "Unit Head"));
        String bannerBg = accepted ? "#15803d" : "#dc2626";
        String decisionTitle = accepted ? "Accepted" : "Rejected";
        String decisionVerb = accepted ? "accepted" : "rejected";
        String commentRow = n.getUnitHeadComment() != null && !n.getUnitHeadComment().isBlank()
                ? """
                              <tr>
                                <td style="border:1px solid #e2e8f0;background:#f8fafc;font-weight:bold;">Supervisor Comment</td>
                                <td style="border:1px solid #e2e8f0;">%s</td>
                              </tr>
                """.formatted(esc(n.getUnitHeadComment()))
                : "";

        return """
                <!DOCTYPE html>
                <html>
                <body style="margin:0;padding:0;background:#f4f6f8;font-family:Arial,Helvetica,sans-serif;color:#0f172a;">
                  <table width="100%%" cellpadding="0" cellspacing="0" style="padding:24px 0;">
                    <tr><td align="center">
                      <table width="600" cellpadding="0" cellspacing="0"
                             style="background:#ffffff;border-radius:12px;border:1px solid #cbd5e1;overflow:hidden;">
                        <tr>
                          <td style="background:%s;color:#ffffff;padding:18px 24px;">
                            <div style="font-size:12px;font-weight:bold;text-transform:uppercase;letter-spacing:1px;opacity:0.9;">
                              Department of Refugees
                            </div>
                            <div style="font-size:18px;font-weight:bold;margin-top:4px;">
                              Out-of-Office Notification %s (%s)
                            </div>
                          </td>
                        </tr>
                        <tr>
                          <td style="padding:24px;">
                            <p style="margin:0 0 14px;font-size:14px;color:#334155;">
                              Dear <strong>%s</strong>, your Out-of-Office Notification has been <strong>%s</strong> by <strong>%s</strong>.
                            </p>
                            <table width="100%%" cellpadding="8" cellspacing="0" style="border-collapse:collapse;font-size:13px;">
                              <tr>
                                <td style="border:1px solid #e2e8f0;background:#f8fafc;font-weight:bold;width:34%%;">Reference No.</td>
                                <td style="border:1px solid #e2e8f0;">%s</td>
                              </tr>
                              <tr>
                                <td style="border:1px solid #e2e8f0;background:#f8fafc;font-weight:bold;">Status</td>
                                <td style="border:1px solid #e2e8f0;"><strong>%s</strong></td>
                              </tr>
                              <tr>
                                <td style="border:1px solid #e2e8f0;background:#f8fafc;font-weight:bold;">Reviewed By</td>
                                <td style="border:1px solid #e2e8f0;">%s</td>
                              </tr>
                              %s<tr>
                                <td style="border:1px solid #e2e8f0;background:#f8fafc;font-weight:bold;">Destination &amp; Host</td>
                                <td style="border:1px solid #e2e8f0;"><strong>%s</strong> — %s</td>
                              </tr>
                              <tr>
                                <td style="border:1px solid #e2e8f0;background:#f8fafc;font-weight:bold;">Scheduled Dates</td>
                                <td style="border:1px solid #e2e8f0;">%s → %s</td>
                              </tr>
                              <tr>
                                <td style="border:1px solid #e2e8f0;background:#f8fafc;font-weight:bold;">Purpose</td>
                                <td style="border:1px solid #e2e8f0;">%s</td>
                              </tr>
                            </table>
                            <div style="margin-top:20px;">
                              <a href="%s" style="display:inline-block;background:#005eb8;color:#ffffff;text-decoration:none;padding:10px 18px;border-radius:6px;font-size:13px;font-weight:bold;">
                                View Notification
                              </a>
                            </div>
                          </td>
                        </tr>
                      </table>
                    </td></tr>
                  </table>
                </body>
                </html>
                """.formatted(
                bannerBg,
                esc(decisionTitle),
                esc(n.getReferenceNumber()),
                esc(n.getOfficerName()),
                esc(decisionVerb),
                esc(reviewer),
                esc(n.getReferenceNumber()),
                esc(decisionTitle),
                esc(reviewer),
                commentRow,
                esc(n.getDestination()),
                esc(n.getHostOrganization()),
                esc(formatDateWithTime(n.getStartDate(), n.getStartTime())),
                esc(formatDateWithTime(n.getEndDate(), n.getEndTime())),
                esc(n.getPurpose()),
                esc(viewUrl)
        );
    }

    private String buildActorDecisionWhatsAppText(OutOfOfficeNotification n, boolean accepted) {
        String viewUrl = String.format("%s/out-of-office/%s/view-report",
                trimSlash(portalBaseUrl), n.getId());
        String reviewer = firstNonBlank(n.getUnitHeadReviewedBy(), firstNonBlank(n.getUnitHeadName(), "Unit Head"));
        String decisionLabel = accepted ? "ACCEPTED" : "REJECTED";
        String commentLine = n.getUnitHeadComment() != null && !n.getUnitHeadComment().isBlank()
                ? "\nYour Comment: " + n.getUnitHeadComment().trim()
                : "";

        return """
                *Confirmation: Out-of-Office Notification %s (%s)*
                Dear *%s*, you have *%s* the Out-of-Office Notification submitted by *%s* (%s).%s
                Destination: *%s* (%s)
                Scheduled Dates: %s to %s
                Purpose: %s
                View Notification: %s
                """.formatted(
                decisionLabel,
                safe(n.getReferenceNumber()),
                safe(reviewer),
                accepted ? "accepted" : "rejected",
                safe(n.getOfficerName()),
                safe(n.getOfficerRole()),
                commentLine,
                safe(n.getDestination()),
                safe(n.getHostOrganization()),
                formatDateWithTime(n.getStartDate(), n.getStartTime()),
                formatDateWithTime(n.getEndDate(), n.getEndTime()),
                safe(n.getPurpose()),
                viewUrl
        ).trim();
    }

    private String buildActorDecisionEmailHtml(OutOfOfficeNotification n, boolean accepted) {
        String viewUrl = String.format("%s/out-of-office/%s/view-report",
                trimSlash(portalBaseUrl), n.getId());
        String reviewer = firstNonBlank(n.getUnitHeadReviewedBy(), firstNonBlank(n.getUnitHeadName(), "Unit Head"));
        String bannerBg = accepted ? "#15803d" : "#dc2626";
        String decisionTitle = accepted ? "Accepted" : "Rejected";
        String decisionVerb = accepted ? "accepted" : "rejected";
        String commentRow = n.getUnitHeadComment() != null && !n.getUnitHeadComment().isBlank()
                ? """
                              <tr>
                                <td style="border:1px solid #e2e8f0;background:#f8fafc;font-weight:bold;">Your Comment</td>
                                <td style="border:1px solid #e2e8f0;">%s</td>
                              </tr>
                """.formatted(esc(n.getUnitHeadComment()))
                : "";

        return """
                <!DOCTYPE html>
                <html>
                <body style="margin:0;padding:0;background:#f4f6f8;font-family:Arial,Helvetica,sans-serif;color:#0f172a;">
                  <table width="100%%" cellpadding="0" cellspacing="0" style="padding:24px 0;">
                    <tr><td align="center">
                      <table width="600" cellpadding="0" cellspacing="0"
                             style="background:#ffffff;border-radius:12px;border:1px solid #cbd5e1;overflow:hidden;">
                        <tr>
                          <td style="background:%s;color:#ffffff;padding:18px 24px;">
                            <div style="font-size:12px;font-weight:bold;text-transform:uppercase;letter-spacing:1px;opacity:0.9;">
                              Department of Refugees
                            </div>
                            <div style="font-size:18px;font-weight:bold;margin-top:4px;">
                              Confirmation: Out-of-Office Notification %s (%s)
                            </div>
                          </td>
                        </tr>
                        <tr>
                          <td style="padding:24px;">
                            <p style="margin:0 0 14px;font-size:14px;color:#334155;">
                              Dear <strong>%s</strong>, you have <strong>%s</strong> the Out-of-Office Notification submitted by <strong>%s</strong>.
                            </p>
                            <table width="100%%" cellpadding="8" cellspacing="0" style="border-collapse:collapse;font-size:13px;">
                              <tr>
                                <td style="border:1px solid #e2e8f0;background:#f8fafc;font-weight:bold;width:34%%;">Reference No.</td>
                                <td style="border:1px solid #e2e8f0;">%s</td>
                              </tr>
                              <tr>
                                <td style="border:1px solid #e2e8f0;background:#f8fafc;font-weight:bold;">Staff name</td>
                                <td style="border:1px solid #e2e8f0;"><strong>%s</strong> (%s)</td>
                              </tr>
                              <tr>
                                <td style="border:1px solid #e2e8f0;background:#f8fafc;font-weight:bold;">Decision</td>
                                <td style="border:1px solid #e2e8f0;"><strong>%s</strong></td>
                              </tr>
                              %s<tr>
                                <td style="border:1px solid #e2e8f0;background:#f8fafc;font-weight:bold;">Destination &amp; Host</td>
                                <td style="border:1px solid #e2e8f0;"><strong>%s</strong> — %s</td>
                              </tr>
                              <tr>
                                <td style="border:1px solid #e2e8f0;background:#f8fafc;font-weight:bold;">Scheduled Dates</td>
                                <td style="border:1px solid #e2e8f0;">%s → %s</td>
                              </tr>
                              <tr>
                                <td style="border:1px solid #e2e8f0;background:#f8fafc;font-weight:bold;">Purpose</td>
                                <td style="border:1px solid #e2e8f0;">%s</td>
                              </tr>
                            </table>
                            <div style="margin-top:20px;">
                              <a href="%s" style="display:inline-block;background:#005eb8;color:#ffffff;text-decoration:none;padding:10px 18px;border-radius:6px;font-size:13px;font-weight:bold;">
                                View Notification
                              </a>
                            </div>
                          </td>
                        </tr>
                      </table>
                    </td></tr>
                  </table>
                </body>
                </html>
                """.formatted(
                bannerBg,
                esc(decisionTitle),
                esc(n.getReferenceNumber()),
                esc(reviewer),
                esc(decisionVerb),
                esc(n.getOfficerName()),
                esc(n.getReferenceNumber()),
                esc(n.getOfficerName()),
                esc(n.getOfficerRole()),
                esc(decisionTitle),
                commentRow,
                esc(n.getDestination()),
                esc(n.getHostOrganization()),
                esc(formatDateWithTime(n.getStartDate(), n.getStartTime())),
                esc(formatDateWithTime(n.getEndDate(), n.getEndTime())),
                esc(n.getPurpose()),
                esc(viewUrl)
        );
    }

    private static String formatDateWithTime(java.time.LocalDate date, java.time.LocalTime time) {
        if (date == null) return "—";
        if (time == null) return date + " (Time N/A)";
        String hhmm = time.toString();
        if (hhmm.length() > 5) hhmm = hhmm.substring(0, 5);
        return date + " (" + hhmm + ")";
    }

    private static String safe(String val) {
        return val != null && !val.isBlank() ? val.trim() : "—";
    }

    private static String esc(String val) {
        return HtmlUtils.htmlEscape(safe(val));
    }

    private static String trimSlash(String url) {
        if (url == null || url.isBlank()) return "http://localhost:4300";
        String c = url.trim();
        while (c.endsWith("/")) {
            c = c.substring(0, c.length() - 1);
        }
        if (c.endsWith(":500")) {
            c = c + "0";
        }
        return c;
    }
}

