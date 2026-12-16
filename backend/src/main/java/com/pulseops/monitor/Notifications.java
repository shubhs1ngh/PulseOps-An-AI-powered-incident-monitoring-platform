package com.pulseops.monitor;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.*;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@EnableAsync
public class Notifications {
    private final AdviceService advice;
    private final JdbcTemplate db;
    private final ObjectProvider<JavaMailSender> sender;
    private final String from;

    public Notifications(AdviceService advice,JdbcTemplate db,ObjectProvider<JavaMailSender> sender,
                         @Value("${MAIL_FROM:}") String from) {
        this.advice=advice;
        this.db=db;
        this.sender=sender;
        this.from=from;
    }

    @Async
    @TransactionalEventListener
    public void explain(Recorder.Event event) {
        if (event.kind().equals("OPEN")) advice.generate(event.incidentId());
    }

    @Async
    @TransactionalEventListener
    public void email(Recorder.Event event) {
        if (event.incidentId()==null || from.isBlank() || sender.getIfAvailable()==null) return;
        var recipients = db.queryForList("SELECT email FROM users WHERE role IN ('ADMIN','DEVELOPER')",String.class);
        for (String email : recipients) {
            var message = new SimpleMailMessage();
            message.setFrom(from);
            message.setTo(email);
            message.setSubject("PulseOps incident #"+event.incidentId()+" "+event.kind());
            message.setText("Service #"+event.serviceId()+" is "+event.state()+". Open PulseOps for details.");
            try { sender.getObject().send(message); }
            catch (org.springframework.mail.MailException failure) {
                System.getLogger("PulseOps").log(System.Logger.Level.WARNING,"Email delivery failed");
            }
        }
    }
}
