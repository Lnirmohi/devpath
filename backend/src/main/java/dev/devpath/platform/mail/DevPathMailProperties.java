package dev.devpath.platform.mail;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param from sender address (DEVPATH_MAIL_FROM)
 * @param fromName optional display name
 */
@ConfigurationProperties("devpath.mail")
public record DevPathMailProperties(String from, String fromName) {}
