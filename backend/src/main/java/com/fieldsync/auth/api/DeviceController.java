package com.fieldsync.auth.api;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import com.fieldsync.auth.api.dto.DeviceRegistrationRequest;
import com.fieldsync.auth.api.dto.DeviceView;
import com.fieldsync.auth.application.DeviceService;
import com.fieldsync.auth.application.DeviceService.DeviceRegistration;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Device registration and revocation for the authenticated user. Revoking a device blocks its
 * access tokens immediately (through token validation) and revokes its unused refresh tokens.
 */
@RestController
@RequestMapping("/api/v1/devices")
public class DeviceController {

	private final DeviceService deviceService;

	public DeviceController(DeviceService deviceService) {
		this.deviceService = deviceService;
	}

	@PostMapping
	public DeviceView register(@AuthenticationPrincipal Jwt jwt,
			@Valid @RequestBody DeviceRegistrationRequest request) {
		DeviceRegistration registration = deviceService.registerOrUpdate(userId(jwt), request.installId(),
				request.name(), request.platform(), request.appVersion());
		return DeviceView.from(registration.device());
	}

	@GetMapping
	public List<DeviceView> list(@AuthenticationPrincipal Jwt jwt) {
		return deviceService.listDevices(userId(jwt)).stream().map(DeviceView::from).toList();
	}

	@DeleteMapping("/{deviceId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void revoke(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID deviceId) {
		deviceService.revoke(userId(jwt), deviceId);
	}

	private static UUID userId(Jwt jwt) {
		return UUID.fromString(jwt.getSubject());
	}

}
