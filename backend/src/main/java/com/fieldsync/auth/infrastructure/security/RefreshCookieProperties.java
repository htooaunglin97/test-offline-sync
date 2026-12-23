package com.fieldsync.auth.infrastructure.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.security.refresh-cookie")
public class RefreshCookieProperties {

	/** Name of the HttpOnly cookie that carries the opaque refresh token. */
	private String name = "fieldsync_refresh";

	/** Mark the refresh cookie Secure. Keep false only for plain-HTTP local development. */
	private boolean secure = false;

	public String getName() {
		return name;
	}

	public void setName(String name) {
		this.name = name;
	}

	public boolean isSecure() {
		return secure;
	}

	public void setSecure(boolean secure) {
		this.secure = secure;
	}

}
