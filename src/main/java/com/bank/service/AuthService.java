package com.bank.service;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.logging.Logger;
import java.util.regex.Pattern;

import com.bank.dao.CustomerDAO;
import com.bank.exception.AccountLockedException;
import com.bank.exception.BankException;
import com.bank.exception.InvalidPinException;
import com.bank.exception.ValidationException;
import com.bank.model.Admin;
import com.bank.model.Customer;
import com.bank.model.User;
import com.bank.util.PasswordUtil;
import com.bank.util.TransactionManager;

/** Registration, login (with lock after 3 wrong PINs), PIN changes, and unlocking users. */
public class AuthService {

    public static final int MAX_FAILED_ATTEMPTS = 3;

    private static final Logger LOG = Logger.getLogger(AuthService.class.getName());
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Pattern PHONE = Pattern.compile("^\\+?[0-9]{7,15}$");
    private static final Pattern PIN = Pattern.compile("^[0-9]{4,6}$");
    private static final int MAX_NAME_LENGTH = 100;
    private static final int MAX_EMAIL_LENGTH = 150;
    private static final String ADMIN_NAME = "Bank Admin";
    private static final String ADMIN_PHONE = "0000000";

    private final TransactionManager tx;
    private final CustomerDAO customerDAO;

    public AuthService(TransactionManager tx, CustomerDAO customerDAO) {
        this.tx = tx;
        this.customerDAO = customerDAO;
    }

    public User register(String name, String email, String phone, String pin) throws BankException {
        String cleanName = requireName(name);
        String cleanEmail = requireEmail(email);
        String cleanPhone = requirePhone(phone);
        requirePinFormat(pin);
        String pinHash = PasswordUtil.hash(pin);

        long id = tx.inTransaction(conn -> {
            if (customerDAO.findByEmail(conn, cleanEmail).isPresent()) {
                throw new ValidationException("An account with this email already exists.");
            }
            return customerDAO.save(conn, new Customer(0, cleanName, cleanEmail, cleanPhone, pinHash, 0, false));
        });
        LOG.info("Registered customer id=" + id);
        return new Customer(id, cleanName, cleanEmail, cleanPhone, pinHash, 0, false);
    }

    /**
     * Logs in with email and PIN. Each wrong PIN is counted; the third one locks the login.
     * The message never says whether the email exists, so nobody can use it to find customers.
     */
    public User login(String email, String pin) throws BankException {
        String cleanEmail = normalizeEmail(email);
        String typedPin = pin == null ? "" : pin;

        // The failed-attempt count must be SAVED even though login fails, so we decide inside the
        // transaction and throw only after it has been committed.
        LoginResult result = tx.inTransaction(conn -> {
            Optional<User> found = customerDAO.findByEmail(conn, cleanEmail);
            if (found.isEmpty()) {
                return LoginResult.failed(false);
            }
            User user = found.get();
            if (user.isLocked()) {
                return LoginResult.failed(true);
            }
            if (PasswordUtil.verify(typedPin, user.getPinHash())) {
                if (user.getFailedLoginAttempts() > 0) {
                    customerDAO.updateLoginState(conn, user.getId(), 0, false);
                }
                return LoginResult.success(user);
            }
            int failedAttempts = user.getFailedLoginAttempts() + 1;
            boolean lockNow = failedAttempts >= MAX_FAILED_ATTEMPTS;
            customerDAO.updateLoginState(conn, user.getId(), failedAttempts, lockNow);
            if (lockNow) {
                LOG.warning("Login locked after too many wrong PINs, user id=" + user.getId());
            }
            return LoginResult.failed(lockNow);
        });

        if (result.locked()) {
            throw new AccountLockedException();
        }
        if (result.user() == null) {
            throw new InvalidPinException("Wrong email or PIN.");
        }
        LOG.info("User logged in, id=" + result.user().getId());
        return result.user();
    }

    public void changePin(User user, String currentPin, String newPin) throws BankException {
        requirePinFormat(newPin);
        String newHash = PasswordUtil.hash(newPin);
        tx.inTransaction(conn -> {
            User fresh = customerDAO.findById(conn, user.getId()).orElseThrow(
                    () -> new ValidationException("User not found."));
            if (currentPin == null || !PasswordUtil.verify(currentPin, fresh.getPinHash())) {
                throw new InvalidPinException("Your current PIN is wrong.");
            }
            customerDAO.updatePinHash(conn, user.getId(), newHash);
            return null;
        });
        LOG.info("PIN changed, user id=" + user.getId());
    }

    /**
     * Creates the first admin login from app.properties, if no admin exists yet.
     *
     * @return true if a new admin was created
     */
    public boolean ensureAdminExists(String email, String pin) throws BankException {
        String cleanEmail = requireEmail(email);
        requirePinFormat(pin);
        boolean created = tx.inTransaction(conn -> {
            if (customerDAO.adminExists(conn)) {
                return false;
            }
            if (customerDAO.findByEmail(conn, cleanEmail).isPresent()) {
                throw new ValidationException("admin.email in app.properties is already used by a customer.");
            }
            customerDAO.save(conn, new Admin(0, ADMIN_NAME, cleanEmail, ADMIN_PHONE, PasswordUtil.hash(pin), 0, false));
            return true;
        });
        if (created) {
            LOG.info("Created the first admin login");
        }
        return created;
    }

    public List<User> listUsers(User admin) throws BankException {
        AccessGuard.requireAdmin(admin);
        return tx.inTransaction(customerDAO::findAll);
    }

    public void unlockUser(User admin, long userId) throws BankException {
        AccessGuard.requireAdmin(admin);
        tx.inTransaction(conn -> {
            customerDAO.updateLoginState(conn, userId, 0, false);
            return null;
        });
        LOG.info("Admin id=" + admin.getId() + " unlocked user id=" + userId);
    }

    private static String requireName(String name) throws ValidationException {
        if (name == null || name.isBlank()) {
            throw new ValidationException("Enter your name.");
        }
        if (name.trim().length() > MAX_NAME_LENGTH) {
            throw new ValidationException("Name can be at most " + MAX_NAME_LENGTH + " characters.");
        }
        return name.trim();
    }

    private static String requireEmail(String email) throws ValidationException {
        String clean = normalizeEmail(email);
        if (clean.length() > MAX_EMAIL_LENGTH || !EMAIL.matcher(clean).matches()) {
            throw new ValidationException("Enter a valid email address.");
        }
        return clean;
    }

    private static String requirePhone(String phone) throws ValidationException {
        String clean = phone == null ? "" : phone.replace(" ", "").replace("-", "");
        if (!PHONE.matcher(clean).matches()) {
            throw new ValidationException("Enter a valid phone number (7 to 15 digits).");
        }
        return clean;
    }

    private static void requirePinFormat(String pin) throws ValidationException {
        if (pin == null || !PIN.matcher(pin).matches()) {
            throw new ValidationException("PIN must be 4 to 6 digits.");
        }
    }

    private static String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    /** What happened inside the login transaction. user is null when login failed. */
    private record LoginResult(User user, boolean locked) {

        static LoginResult success(User user) {
            return new LoginResult(user, false);
        }

        static LoginResult failed(boolean locked) {
            return new LoginResult(null, locked);
        }
    }
}
