package com.example.avibiotech.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class EmailService {

    @Autowired(required = false)
    private JavaMailSender mailSender;

    @Value("${alert.email.to:}")
    private String alertEmailTo;

    @Value("${alert.email.from:avibiotech@gmail.com}")
    private String alertEmailFrom;

    public void sendAlertEmail(String nodeId, String sensor, double value,
                                double threshold, String level) {
        if (mailSender == null || alertEmailTo == null || alertEmailTo.isBlank()) {
            System.out.println("[Email] Not configured — skipping email for " + nodeId);
            return;
        }
        try {
            SimpleMailMessage msg = new SimpleMailMessage();
            msg.setFrom(alertEmailFrom);
            msg.setTo(alertEmailTo);
            msg.setSubject("[AVIBIOTECH] " + level + " Alert — " + sensor + " on " + nodeId);
            msg.setText(
                "AVIBIOTECH — Automatic Alert\n\n" +
                "Level     : " + level + "\n" +
                "Node      : " + nodeId + "\n" +
                "Sensor    : " + sensor + "\n" +
                "Value     : " + String.format("%.1f", value) + "\n" +
                "Threshold : " + String.format("%.1f", threshold) + "\n\n" +
                "Please check the building immediately.\n\n" +
                "-- AVIBIOTECH Smart Monitoring"
            );
            mailSender.send(msg);
            System.out.println("[Email] Alert sent to " + alertEmailTo);
        } catch (Exception e) {
            System.err.println("[Email] Send error: " + e.getMessage());
        }
    }
}
