package mn.inventory.service;

import java.util.List;
import mn.inventory.exception.DatabaseException;
import mn.inventory.exception.ValidationException;
import mn.inventory.repository.AuthRepository;
import mn.inventory.repository.AuthRepository.Credentials;
import mn.inventory.repository.AuthRepository.LoginAttempt;

public final class AuthService {
    private final AuthRepository repository;
    private final PasswordHasher passwords = new PasswordHasher();
    private Long currentUserId;

    public AuthService(AuthRepository repository) {
        this.repository = repository;
    }

    public void register(String input, char[] password) throws DatabaseException, ValidationException {
        String username = normalizeUsername(input);
        if (username.isEmpty()) {
            throw new ValidationException("Хэрэглэгчийн нэр хоосон байж болохгүй.");
        }
        if (passwordIsBlank(password)) {
            throw new ValidationException("Нууц үг хоосон байж болохгүй.");
        }
        if (!repository.createUser(username, passwords.hash(password))) {
            throw new ValidationException("Энэ хэрэглэгчийн нэр бүртгэлтэй байна.");
        }
    }

    public boolean login(String input, char[] password) throws DatabaseException {
        logout();
        String username = normalizeUsername(input);
        Credentials user = username.isEmpty() ? null : repository.findCredentials(username).orElse(null);
        boolean successful = false;
        if (!passwordIsBlank(password)) {
            if (user == null) {
                passwords.checkUnknownUser(password);
            } else {
                successful = passwords.matches(password, user.passwordHash());
            }
        }

        Long userId = user == null ? null : user.userId();
        repository.recordAttempt(userId, username, successful);
        if (successful) {
            currentUserId = userId;
        }
        return successful;
    }

    public boolean isLoggedIn() {
        return currentUserId != null;
    }

    public void logout() {
        currentUserId = null;
    }

    public List<LoginAttempt> history() throws DatabaseException, ValidationException {
        requireLogin();
        return repository.findHistory(currentUserId);
    }

    public void requireLogin() throws ValidationException {
        if (!isLoggedIn()) {
            throw new ValidationException("Энэ үйлдлийг хийхийн тулд нэвтэрнэ үү.");
        }
    }

    private static String normalizeUsername(String username) {
        return username == null ? "" : username.strip();
    }

    private static boolean passwordIsBlank(char[] password) {
        if (password != null) {
            for (char character : password) {
                if (!Character.isWhitespace(character)) {
                    return false;
                }
            }
        }
        return true;
    }
}
