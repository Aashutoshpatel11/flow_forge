package com.flowForge.service;

import com.flowForge.entity.dto.UserLoginRequestDto;
import com.flowForge.entity.dto.UserLoginResponseDto;
import com.flowForge.entity.dto.UserRegistrationRequestDto;
import com.flowForge.entity.model.User;
import com.flowForge.enums.Role;
import com.flowForge.enums.TokenType;
import com.flowForge.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Setter
public class AuthService {
    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RoleService roleService;
    private final AuthenticationManager authenticationManager;
    private final Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

    public String registerUser(UserRegistrationRequestDto userDto){
        User newUser = new User();
        newUser.setName(userDto.getName());
        newUser.setEmail(userDto.getEmail());

        newUser.addRole( roleService.getRoleByName(Role.BASIC_USER) );
        newUser.addRole( roleService.getRoleByName(Role.ADVANCE_USER) );

        newUser.setPassword(passwordEncoder.encode(userDto.getPassword()));

        User savedUser = userRepository.save(newUser);
        return "User Registered Successfully";
    }

    public ResponseEntity<UserLoginResponseDto> loginUser(UserLoginRequestDto userDto){
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(
                        userDto.getEmail(),
                        userDto.getPassword()
                )
        );

        User user = userRepository.getUserByEmail(userDto.getEmail());

        UserLoginResponseDto response = new UserLoginResponseDto();

        String accessToken = jwtService.generateToken(user, TokenType.ACCESS_TOKEN);
        String refreshToken = jwtService.generateToken(user, TokenType.REFRESH_TOKEN);

        user.setRefreshToken(refreshToken);
        userRepository.save(user);

        ResponseCookie cookie = ResponseCookie.from("access-token", accessToken)
                .httpOnly(true)
                .secure(true)
                .path("/")
                .sameSite("None")
                .maxAge(60*60*24*4)
                .build();

        response.setToken(accessToken);

        return ResponseEntity.status(HttpStatus.OK)
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .body(response);
    }

    public void logout(){
        try {
            String currentUserEmail = authentication.getName();

            User user = this.findByEmail(currentUserEmail);
            user.setRefreshToken("");
            userRepository.save(user);
        } catch (Exception e) {
            log.error(e.getMessage());
        }
    }

    public User getCurrentUser() throws IllegalAccessException {
        try {
            String currentUserEmail = SecurityContextHolder.getContext().getAuthentication().getPrincipal().toString();
            return this.findByEmail(currentUserEmail);
        }catch (Exception e){
            log.error(e.getMessage());
            throw new IllegalAccessException("Cant Identify the user");
        }
    }

    public User findByEmail(String email){
        return userRepository.getUserByEmail(email);
    }

    public String getCurrentUserPrincipal(){
        return SecurityContextHolder.getContext().getAuthentication().getPrincipal().toString();
    }

}
