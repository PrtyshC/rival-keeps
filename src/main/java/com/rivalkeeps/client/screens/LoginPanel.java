package com.rivalkeeps.client.screens;

import java.awt.FlowLayout;
import java.awt.GridBagLayout;
import java.awt.GridLayout;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;

import com.rivalkeeps.client.ui.MenuBackdrop;
import com.rivalkeeps.client.ui.Ui;

/**
 * The first screen: a user name, a password, and Log in or Register, on a paper card over the battlefield.
 * It checks only the shape of the name before sending; the server decides everything else and says why in a
 * short code, which is shown as text here. Runs on the EDT.
 */
public final class LoginPanel extends MenuBackdrop {

    private static final long serialVersionUID = 1L;

    /** What the panel asks the router to send. The password is raw here; the router encodes it. */
    public interface Actions {
        void logIn(String name, String password);

        void register(String name, String password);
    }

    private static final int MIN_PASSWORD = 6;

    private final JTextField name = Ui.field(16);
    private final JPasswordField password = Ui.passwordField(16);
    private final JButton logIn = Ui.button("Log in", () -> submit(false));
    private final JButton register = Ui.button("Register", () -> submit(true));
    private final JLabel status = Ui.label(" ");
    private final transient Actions actions;

    public LoginPanel(Actions actions) {
        super(new GridBagLayout(), "RIVAL KEEPS");
        this.actions = actions;
        JPanel card = Ui.paper(new GridLayout(0, 1, 0, 8));
        JPanel buttonRow = Ui.panel(new FlowLayout(FlowLayout.CENTER, 12, 0));
        buttonRow.add(logIn);
        buttonRow.add(register);
        card.add(Ui.title("Enter your keep"));
        card.add(Ui.label("User name"));
        card.add(name);
        card.add(Ui.label("Password"));
        card.add(password);
        card.add(buttonRow);
        card.add(status);
        add(card);
        name.addActionListener(e -> password.requestFocusInWindow());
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
            case "NAME_TAKEN" -> "That name is taken. Log in, or pick another.";
            case "BAD_CREDENTIALS" -> "Wrong name or password.";
            case "ALREADY_ONLINE" -> "That account is logged in somewhere else.";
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
