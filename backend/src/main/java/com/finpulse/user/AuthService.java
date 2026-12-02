package com.finpulse.user;

import com.finpulse.config.JwtProperties;
import com.finpulse.shared.error.ConflictException;
import com.finpulse.user.AuthDtos.LoginRequest;
import com.finpulse.user.AuthDtos.RegisterRequest;
import com.finpulse.user.AuthDtos.TokenResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    /** Hash válido usado quando o e-mail não existe, para o login ter custo semelhante (dificulta enumeração). */
    private final String dummyHash;

    private final UserRepository users;
    private final FinancialProfileRepository profiles;
    private final PasswordEncoder passwordEncoder;
    private final JwtEncoder jwtEncoder;
    private final JwtProperties jwtProps;

    public AuthService(UserRepository users, FinancialProfileRepository profiles, PasswordEncoder passwordEncoder,
            JwtEncoder jwtEncoder, JwtProperties jwtProps) {
        this.users = users;
        this.profiles = profiles;
        this.passwordEncoder = passwordEncoder;
        this.jwtEncoder = jwtEncoder;
        this.jwtProps = jwtProps;
        this.dummyHash = passwordEncoder.encode("dummy-password-for-timing");
    }

    @Transactional
    public TokenResponse register(RegisterRequest req) {
        String email = normalizeEmail(req.email());
        if (users.existsByEmail(email)) {
            throw new ConflictException("Este e-mail já está cadastrado.");
        }
        User user;
        try {
            user = users.saveAndFlush(new User(email, passwordEncoder.encode(req.password())));
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("Este e-mail já está cadastrado.");
        }
        profiles.save(new FinancialProfile(user.getId()));
        return issueToken(user);
    }

    @Transactional(readOnly = true)
    public TokenResponse login(LoginRequest req) {
        var user = users.findByEmail(normalizeEmail(req.email()));
        String hash = user.map(User::getPasswordHash).orElse(dummyHash);
        boolean matches = passwordEncoder.matches(req.password(), hash);
        if (user.isEmpty() || !matches) {
            throw new BadCredentialsException("invalid credentials");
        }
        return issueToken(user.get());
    }

    private TokenResponse issueToken(User user) {
        Instant now = Instant.now();
        Duration ttl = Duration.ofMinutes(jwtProps.ttlMinutes());
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(jwtProps.issuer())
                .subject(user.getId().toString())
                .issuedAt(now)
                .expiresAt(now.plus(ttl))
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new TokenResponse(token, "Bearer", ttl.toSeconds());
    }

    static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
