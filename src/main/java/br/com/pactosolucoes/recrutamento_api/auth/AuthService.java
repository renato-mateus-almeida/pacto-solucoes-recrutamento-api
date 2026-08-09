package br.com.pactosolucoes.recrutamento_api.auth;

import br.com.pactosolucoes.recrutamento_api.user.UserEntity;
import br.com.pactosolucoes.recrutamento_api.user.UserRepository;
import java.time.Instant;

import br.com.pactosolucoes.recrutamento_api.user.UserRole;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import br.com.pactosolucoes.recrutamento_api.shared.exception.BusinessException;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtEncoder jwtEncoder;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder, JwtEncoder jwtEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtEncoder = jwtEncoder;
    }

    public RegisterResponse register(RegisterRequest request) {
        validateEmailNotRegistered(request.email());
        UserEntity user = saveUser(request);
        return RegisterResponse.from(user);
    }

    public TokenResponse login(LoginRequest request) {
        UserEntity user = findUserByEmailForLogin(request.email());
        validatePassword(request.password(), user.getPassword());
        return createTokenResponse(user);
    }

    private void validateEmailNotRegistered(String email) {
        if (userRepository.findByEmail(email).isPresent()) {
            throw new BusinessException("Email already registered", HttpStatus.CONFLICT);
        }
    }

    private UserEntity saveUser(RegisterRequest request) {
        UserEntity user = new UserEntity(
                request.email(),
                passwordEncoder.encode(request.password()),
                request.name(),
                UserRole.USER);
        return userRepository.save(user);
    }

    private UserEntity findUserByEmailForLogin(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new BusinessException("Invalid credentials", HttpStatus.UNAUTHORIZED));
    }

    private void validatePassword(String rawPassword, String encodedPassword) {
        if (!passwordEncoder.matches(rawPassword, encodedPassword)) {
            throw new BusinessException("Invalid credentials", HttpStatus.UNAUTHORIZED);
        }
    }

    private TokenResponse createTokenResponse(UserEntity user) {
        return new TokenResponse(generateToken(user), user.getName(), user.getRole().name());
    }

    private String generateToken(UserEntity user) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("recrutamento-api")
                .issuedAt(now)
                .expiresAt(now.plusSeconds(86400)) // 24 horas
                .subject(user.getEmail())
                .claim("scope", user.getRole().name())
                .build();
        return jwtEncoder.encode(JwtEncoderParameters.from(claims)).getTokenValue();
    }
}
