package com.fieldsync.auth.application;

import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import com.fieldsync.auth.api.dto.LoginRequest;
import com.fieldsync.auth.api.dto.RegisterRequest;
import com.fieldsync.auth.api.dto.UserView;
import com.fieldsync.auth.application.DeviceService.DeviceRegistration;
import com.fieldsync.auth.application.JwtTokenService.IssuedAccessToken;
import com.fieldsync.auth.application.RefreshTokenService.RefreshRotation;
import com.fieldsync.auth.domain.Device;
import com.fieldsync.auth.domain.User;
import com.fieldsync.auth.infrastructure.UserRepository;
import com.fieldsync.common.audit.AuditService;
import com.fieldsync.common.error.ApiException;
import com.fieldsync.common.error.ErrorCode;
import com.fieldsync.sync.domain.SyncStream;
import com.fieldsync.sync.infrastructure.SyncStreamRepository;
import com.fieldsync.workspace.domain.Workspace;
import com.fieldsync.workspace.domain.WorkspaceMember;
import com.fieldsync.workspace.infrastructure.WorkspaceMemberRepository;
import com.fieldsync.workspace.infrastructure.WorkspaceRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Registration, login, refresh-session rotation, logout, and profile lookup.
 */
@Service
public class AuthService {

	public record AuthSession(String accessToken, long expiresInSeconds, String rawRefreshToken, User user,
			Device device) {
	}

	public record RefreshedSession(String accessToken, long expiresInSeconds, String rawRefreshToken) {
	}

	private final UserRepository users;

	private final WorkspaceRepository workspaces;

	private final WorkspaceMemberRepository members;

	private final SyncStreamRepository syncStreams;

	private final DeviceService devices;

	private final RefreshTokenService refreshTokens;

	private final JwtTokenService accessTokens;

	private final PasswordEncoder passwordEncoder;

	private final AuditService audit;

	private final Clock clock;

	/**
	 * Hash of a throwaway password, verified when the email is unknown so both failure paths
	 * perform the same Argon2 work and do not reveal whether an account exists by timing.
	 */
	private final String dummyPasswordHash;

	public AuthService(UserRepository users, WorkspaceRepository workspaces, WorkspaceMemberRepository members,
			SyncStreamRepository syncStreams, DeviceService devices, RefreshTokenService refreshTokens,
			JwtTokenService accessTokens, PasswordEncoder passwordEncoder, AuditService audit, Clock clock) {
		this.users = users;
		this.workspaces = workspaces;
		this.members = members;
		this.syncStreams = syncStreams;
		this.devices = devices;
		this.refreshTokens = refreshTokens;
		this.accessTokens = accessTokens;
		this.passwordEncoder = passwordEncoder;
		this.audit = audit;
		this.clock = clock;
		this.dummyPasswordHash = passwordEncoder.encode("fieldsync-timing-equalisation-dummy");
	}

	/**
	 * Creates the account, an active device, a personal workspace with OWNER membership, and a
	 * refresh session, then returns an authenticated session (auto-login).
	 */
	@Transactional
	public AuthSession register(RegisterRequest request) {
		Instant now = clock.instant();
		String email = normalizeEmail(request.email());
		if (users.existsByEmailIgnoreCase(email)) {
			throw new ApiException(ErrorCode.EMAIL_ALREADY_REGISTERED,
					"An account with this email address already exists.");
		}

		String displayName = request.displayName().trim();
		User user = User.register(UUID.randomUUID(), email, passwordEncoder.encode(request.password()), displayName,
				now);
		users.save(user);

		DeviceRegistration registration = devices.registerOrUpdate(user.getId(), request.installId(),
				request.deviceName(), request.platform(), request.appVersion());
		Device device = registration.device();

		Workspace workspace = Workspace.create(UUID.randomUUID(), personalWorkspaceName(displayName), user.getId(),
				now);
		workspaces.save(workspace);
		members.save(WorkspaceMember.owner(workspace.getId(), user.getId(), now));
		syncStreams.save(SyncStream.initial(workspace.getId(), now));

		audit.record(workspace.getId(), user.getId(), device.getId(), "USER_REGISTERED", "USER", user.getId(),
				Map.of());
		audit.record(workspace.getId(), user.getId(), device.getId(), "WORKSPACE_CREATED", "WORKSPACE",
				workspace.getId(), Map.of("name", workspace.getName()));

		String rawRefreshToken = refreshTokens.issueNewFamily(user, device, now);
		IssuedAccessToken accessToken = accessTokens.issue(user, device);
		return new AuthSession(accessToken.value(), accessToken.expiresInSeconds(), rawRefreshToken, user, device);
	}

	/**
	 * Verifies credentials, registers or updates the device for this browser installation, and
	 * starts a new refresh family. Failed attempts are audited in an independent transaction.
	 */
	@Transactional
	public AuthSession login(LoginRequest request) {
		Instant now = clock.instant();
		String email = normalizeEmail(request.email());
		User user = users.findByEmailIgnoreCase(email).orElse(null);

		String hash = (user != null) ? user.getPasswordHash() : dummyPasswordHash;
		boolean passwordMatches = passwordEncoder.matches(request.password(), hash);
		if (user == null || !passwordMatches) {
			audit.record(null, (user != null) ? user.getId() : null, null, "LOGIN_FAILED", "USER",
					(user != null) ? user.getId() : null, Map.of("reason", "INVALID_CREDENTIALS"));
			throw new ApiException(ErrorCode.AUTH_INVALID_CREDENTIALS, "Invalid email or password.");
		}
		if (!user.isActive()) {
			audit.record(null, user.getId(), null, "LOGIN_FAILED", "USER", user.getId(),
					Map.of("reason", "ACCOUNT_DISABLED"));
			throw new ApiException(ErrorCode.AUTH_ACCOUNT_DISABLED, "This account has been disabled.");
		}

		DeviceRegistration registration = devices.registerOrUpdate(user.getId(), request.installId(),
				request.deviceName(), request.platform(), request.appVersion());
		Device device = registration.device();

		String rawRefreshToken = refreshTokens.issueNewFamily(user, device, now);
		IssuedAccessToken accessToken = accessTokens.issue(user, device);
		audit.record(null, user.getId(), device.getId(), "LOGIN_SUCCEEDED", "USER", user.getId(), Map.of());
		return new AuthSession(accessToken.value(), accessToken.expiresInSeconds(), rawRefreshToken, user, device);
	}

	/**
	 * Rotates the refresh session and issues a new access token. Must not roll back on an
	 * {@link ApiException}: reuse detection and expiry revocations have to be committed.
	 */
	@Transactional(noRollbackFor = ApiException.class)
	public RefreshedSession refresh(String rawRefreshToken) {
		Instant now = clock.instant();
		RefreshRotation rotation = refreshTokens.rotate(rawRefreshToken, now);
		IssuedAccessToken accessToken = accessTokens.issue(rotation.user(), rotation.device());
		return new RefreshedSession(accessToken.value(), accessToken.expiresInSeconds(), rotation.rawToken());
	}

	@Transactional
	public void logout(String rawRefreshToken) {
		refreshTokens.revokeFamilyForRawToken(rawRefreshToken, clock.instant());
	}

	@Transactional(readOnly = true)
	public UserView currentUser(UUID userId) {
		User user = users.findById(userId)
			.orElseThrow(() -> new ApiException(ErrorCode.USER_NOT_FOUND, "User account was not found."));
		return UserView.from(user);
	}

	private static String normalizeEmail(String email) {
		return email.trim().toLowerCase(Locale.ROOT);
	}

	private static String personalWorkspaceName(String displayName) {
		return displayName + "'s workspace";
	}

}
