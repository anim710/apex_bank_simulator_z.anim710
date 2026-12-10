package com.bank.service;

import java.sql.Connection;
import java.sql.SQLException;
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
import com.bank.model.Role;
import com.bank.model.User;
import com.bank.util.PasswordUtil;
import com.bank.util.TransactionManager;

/** Registration, login (with lock after 3 wrong PINs), PIN changes, and unlocking users. */
public class AuthService {

    public static final int MAX_FAILED_ATTEMPTS = 3;

    private static final Logger LOG = Logger.getLogger(AuthService.class.getName());
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Pattern PHONE = Pattern.compile("^\\+?[0-9]{7,15}$");
    /** Bangladeshi NIDs have 10 digits (smart card), 13 or 17 digits (older paper cards). */
    private static final Pattern NID = Pattern.compile("^([0-9]{10}|[0-9]{13}|[0-9]{17})$");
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

    public User register(String name, String email, String phone, String nid, String pin) throws BankException {
        String cleanName = requireName(name);
        String cleanEmail = requireEmail(email);
        String cleanPhone = requirePhone(phone);
        String cleanNid = requireNid(nid);
        requirePinFormat(pin);
        String pinHash = PasswordUtil.hash(pin);

        long id = tx.inTransaction(conn -> {
            if (customerDAO.findByEmail(conn, cleanEmail).isPresent()) {
                throw new ValidationException("An account with this email already exists.");
            }
            if (customerDAO.nidExists(conn, cleanNid)) {
                throw new ValidationException("This NID is already registered.");
            }
            return customerDAO.save(conn,
                    new Customer(0, cleanName, cleanEmail, cleanPhone, cleanNid, pinHash, 0, false));
        });
        LOG.info("Registered customer id=" + id);
        return new Customer(id, cleanName, cleanEmail, cleanPhone, cleanNid, pinHash, 0, false);
    }

    /**
     * Logs in with email and PIN. Each wrong PIN is counted; the third one locks the login.
     * The message never says whether the email exists, so nobody can use it to find customers.
     */
    public User login(String email, String pin) throws BankException {
        String cleanEmail = normalizeEmail(email);
        String typedPin = pin == null ? "" : pin;

        // The wrong-PIN count must be SAVED even though login fails, so the transaction only reports
        // what happened, and we throw after it has been committed.
        LoginResult result = tx.inTransaction(conn -> {
            Optional<User> found = customerDAO.findByEmailForUpdate(conn, cleanEmail);
            if (found.isEmpty()) {
                return new LoginResult(null, PinCheck.WRONG);
            }
            return new LoginResult(found.get(), checkPin(conn, found.get(), typedPin));
        });

        throwUnlessOk(result.check(), "Wrong email or PIN.");
        LOG.info("User logged in, id=" + result.user().getId());
        return result.user();
    }

    /** Wrong current PINs count towards the same 3-strike lock as login. */
    public void changePin(User user, String currentPin, String newPin) throws BankException {
        requirePinFormat(newPin);
        String newHash = PasswordUtil.hash(newPin);
        PinCheck check = tx.inTransaction(conn -> {
            User fresh = customerDAO.findByIdForUpdate(conn, user.getId())
                    .orElseThrow(() -> new ValidationException("User not found."));
            PinCheck result = checkPin(conn, fresh, currentPin == null ? "" : currentPin);
            if (result == PinCheck.OK) {
                customerDAO.updatePinHash(conn, user.getId(), newHash);
            }
            return result;
        });
        throwUnlessOk(check, "Your current PIN is wrong.");
        LOG.info("PIN changed, user id=" + user.getId());
    }

    /**
     * Run at every startup with the admin from app.properties.
     * Creates that admin if no admin exists yet. If that admin is locked out, unlocks it: whoever can edit
     * app.properties already controls the bank, and without this, anyone could lock the admin out for good
     * by typing three wrong PINs.
     *
     * @return true if a new admin was created
     */
    public boolean ensureAdminExists(String email, String pin) throws BankException {
        String cleanEmail = requireEmail(email);
        requirePinFormat(pin);
        boolean created = tx.inTransaction(conn -> {
            Optional<User> configured = customerDAO.findByEmailForUpdate(conn, cleanEmail);
            if (configured.isPresent() && configured.get().getRole() == Role.ADMIN) {
                User admin = configured.get();
                if (admin.isLocked() || admin.getFailedLoginAttempts() > 0) {
                    customerDAO.updateLoginState(conn, admin.getId(), 0, false);
                    LOG.warning("Unlocked admin id=" + admin.getId() + " at startup");
                }
                return false;
            }
            if (customerDAO.adminExists(conn)) {
                return false;
            }
            if (configured.isPresent()) {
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

    /**
     * Checks a PIN for a user whose row is already locked (FOR UPDATE), and saves the result:
     * a right PIN resets the wrong-PIN count, a wrong one adds to it and may lock the login.
     */
    private PinCheck checkPin(Connection conn, User user, String pin) throws SQLException {
        if (user.isLocked()) {
            return PinCheck.LOCKED;
        }
        if (PasswordUtil.verify(pin, user.getPinHash())) {
            if (user.getFailedLoginAttempts() > 0) {
                customerDAO.updateLoginState(conn, user.getId(), 0, false);
            }
            return PinCheck.OK;
        }
        int failedAttempts = user.getFailedLoginAttempts() + 1;
        boolean lockNow = failedAttempts >= MAX_FAILED_ATTEMPTS;
        customerDAO.updateLoginState(conn, user.getId(), failedAttempts, lockNow);
        if (lockNow) {
            LOG.warning("Login locked after too many wrong PINs, user id=" + user.getId());
            return PinCheck.LOCKED;
        }
        return PinCheck.WRONG;
    }

    private static void throwUnlessOk(PinCheck check, String wrongPinMessage) throws BankException {
        if (check == PinCheck.LOCKED) {
            throw new AccountLockedException();
        }
        if (check == PinCheck.WRONG) {
            throw new InvalidPinException(wrongPinMessage);
        }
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

    private static String requireNid(String nid) throws ValidationException {
        String clean = nid == null ? "" : nid.replace(" ", "").replace("-", "");
        if (!NID.matcher(clean).matches()) {
            throw new ValidationException("NID must be 10, 13 or 17 digits.");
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

    private enum PinCheck {
        OK,
        WRONG,
        LOCKED
    }

    /** What happened inside the login transaction. user is null when the email is unknown. */
    private record LoginResult(User user, PinCheck check) {
    }
}
