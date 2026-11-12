package com.rivalkeeps.client.screens;

import java.awt.FlowLayout;

import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;

/**
 * The first screen: a user name, a password, and Log in or Register. It checks only the shape of the name
 * before sending; the server decides everything else and says why in a short code, which is shown as text
 * here. Runs on the EDT.
 */
public final class LoginPanel extends JPanel {

    /** What the panel asks the router to send. The password is raw here; the router encodes it. */
    public interface Actions {
        void logIn(String name, String password);

        void register(String name, String password);
    }

    private static final int MIN_PASSWORD = 6;

    private final JTextField name = new JTextField(16);
    private final JPasswordField password = new JPasswordField(16);
    private final JButton logIn = new JButton("Log in");
    private final JButton register = new JButton("Register");
    private final JLabel status = new JLabel(" ");
    private final Actions actions;

    public LoginPanel(Actions actions) {
        this.actions = actions;
        setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
        JPanel nameRow = new JPanel(new FlowLayout(FlowLayout.CENTER));
        nameRow.add(new JLabel("User name:"));
        nameRow.add(name);
        JPanel passwordRow = new JPanel(new FlowLayout(FlowLayout.CENTER));
        passwordRow.add(new JLabel("Password:"));
        passwordRow.add(password);
        JPanel buttonRow = new JPanel(new FlowLayout(FlowLayout.CENTER));
        buttonRow.add(logIn);
        buttonRow.add(register);
        add(new JLabel("Rival Keeps", JLabel.CENTER));
        add(nameRow);
        add(passwordRow);
        add(buttonRow);
        add(status);
        logIn.addActionListener(e -> submit(false));
        register.addActionListener(e -> submit(true));
        password.addActionListener(e -> submit(false));
    }

    private void submit(boolean registering) {
        String typedName = name.getText().trim();
        String typedPassword = new String(password.getPassword());
        if (!typedName.matches("[A-Za-z0-9_]{3,16}")) {
            status.setText("Use 3 to 16 letters, digits or _ for the name.");
            return;
        }
        if (typedPassword.length() < MIN_PASSWORD) {
            status.setText("The password needs at least " + MIN_PASSWORD + " characters.");
            return;
        }
        setBusy(true);
        status.setText(registering ? "Creating the account..." : "Logging in...");
        if (registering) {
            actions.register(typedName, typedPassword);
        } else {
            actions.logIn(typedName, typedPassword);
        }
    }

    /** The server refused. Show the reason in plain words and let the player try again. */
    public void showRefusal(String code) {
        setBusy(false);
        status.setText(switch (code) {
            case "BAD_NAME" -> "Use 3 to 16 letters, digits or _ for the name.";
            case "BAD_PASSWORD" -> "The password needs " + MIN_PASSWORD + " to 72 characters.";
            case "NAME_TAKEN" -> "That name is already registered. Log in, or pick another name.";
            case "BAD_CREDENTIALS" -> "Wrong name or password.";
            case "ALREADY_ONLINE" -> "That account is logged in somewhere else right now.";
            case "SESSION_EXPIRED" -> "Your session ended while you were away. Log in again.";
            case "SERVER_ERROR" -> "The server could not check the account. Try again.";
            default -> code;
        });
    }

    /** Some other problem (a version mismatch, a lost connection). The text is already readable. */
    public void showMessage(String text) {
        setBusy(false);
        status.setText(text);
    }

    /** Clears the password after a logout, so the next player does not see it. */
    public void reset() {
        password.setText("");
        setBusy(false);
        status.setText(" ");
    }

    private void setBusy(boolean busy) {
        logIn.setEnabled(!busy);
        register.setEnabled(!busy);
    }
}
