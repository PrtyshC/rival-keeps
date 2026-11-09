package com.rivalkeeps.client.screens;

import java.awt.FlowLayout;
import java.util.function.Consumer;

import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;

/**
 * The first screen: a guest name and an Enter button. This is temporary; Phase 7 adds passwords. It only
 * collects the name and shows the server's answer. Runs on the EDT.
 */
public final class LoginPanel extends JPanel {

    private final JTextField name = new JTextField(16);
    private final JButton enter = new JButton("Enter");
    private final JLabel status = new JLabel(" ");
    private final Consumer<String> onLogin;

    public LoginPanel(Consumer<String> onLogin) {
        this.onLogin = onLogin;
        setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
        JPanel row = new JPanel(new FlowLayout(FlowLayout.CENTER));
        row.add(new JLabel("Guest name:"));
        row.add(name);
        row.add(enter);
        add(new JLabel("Rival Keeps", JLabel.CENTER));
        add(row);
        add(status);
        name.addActionListener(e -> submit());
        enter.addActionListener(e -> submit());
    }

    private void submit() {
        String typed = name.getText().trim();
        if (typed.isEmpty()) {
            status.setText("Type a name first.");
            return;
        }
        enter.setEnabled(false);
        status.setText("Logging in...");
        onLogin.accept(typed);
    }

    /** The server refused the login. Let the player try another name. */
    public void showRefusal(String code) {
        enter.setEnabled(true);
        status.setText(switch (code) {
            case "BAD_NAME" -> "Use 3 to 16 letters, digits or _.";
            case "NAME_TAKEN" -> "That name is online right now. Pick another.";
            default -> code;
        });
    }

    /** Some other problem (a version mismatch, a lost connection). The text is already readable. */
    public void showMessage(String text) {
        enter.setEnabled(true);
        status.setText(text);
    }
}
