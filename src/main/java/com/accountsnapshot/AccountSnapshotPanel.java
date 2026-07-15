package com.accountsnapshot;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridLayout;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.PluginPanel;

public final class AccountSnapshotPanel extends PluginPanel
{
	private final JTextArea accountLabel = textArea("Restart RuneLite to initialize", ColorScheme.LIGHT_GRAY_COLOR, true);
	private final JTextArea statusLabel = textArea("No snapshot written", ColorScheme.LIGHT_GRAY_COLOR, true);
	private final JPanel checklist = new JPanel();

	AccountSnapshotPanel(Runnable updateAction, Runnable copyAction, Runnable openFolderAction)
	{
		setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
		setBackground(ColorScheme.DARK_GRAY_COLOR);
		setBorder(BorderFactory.createEmptyBorder(0, 6, 0, 6));

		JLabel title = new JLabel("Account Snapshot");
		title.setFont(title.getFont().deriveFont(Font.BOLD, 16f));
		title.setHorizontalAlignment(JLabel.CENTER);
		title.setAlignmentX(CENTER_ALIGNMENT);
		title.setMaximumSize(new Dimension(Integer.MAX_VALUE, 24));
		accountLabel.setAlignmentX(CENTER_ALIGNMENT);
		statusLabel.setAlignmentX(CENTER_ALIGNMENT);

		add(Box.createRigidArea(new Dimension(0, 10)));
		add(title);
		add(Box.createRigidArea(new Dimension(0, 4)));
		add(accountLabel);
		add(Box.createRigidArea(new Dimension(0, 12)));

		JPanel buttons = new JPanel(new GridLayout(0, 1, 0, 6));
		buttons.setBackground(ColorScheme.DARK_GRAY_COLOR);
		buttons.setMaximumSize(new Dimension(Integer.MAX_VALUE, 110));
		buttons.add(button("Update Snapshot", updateAction));
		buttons.add(button("Update + Copy JSON", copyAction));
		buttons.add(button("Open Snapshot Folder", openFolderAction));
		add(buttons);
		add(Box.createRigidArea(new Dimension(0, 8)));
		add(statusLabel);
		add(Box.createRigidArea(new Dimension(0, 16)));

		JLabel refreshTitle = new JLabel("Refresh checklist");
		refreshTitle.setFont(refreshTitle.getFont().deriveFont(Font.BOLD));
		refreshTitle.setHorizontalAlignment(JLabel.CENTER);
		refreshTitle.setAlignmentX(CENTER_ALIGNMENT);
		refreshTitle.setMaximumSize(new Dimension(Integer.MAX_VALUE, 22));
		add(refreshTitle);

		checklist.setLayout(new BoxLayout(checklist, BoxLayout.Y_AXIS));
		checklist.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		checklist.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
		checklist.setAlignmentX(CENTER_ALIGNMENT);
		checklist.setMaximumSize(new Dimension(Integer.MAX_VALUE, Integer.MAX_VALUE));
		add(checklist);

	}

	void setAccount(String account)
	{
		setText(accountLabel, account == null ? "Restart RuneLite to initialize" : "File profile: " + account);
	}

	void setStatus(String status, boolean error)
	{
		setText(statusLabel, status);
		statusLabel.setForeground(error ? ColorScheme.PROGRESS_ERROR_COLOR : ColorScheme.PROGRESS_COMPLETE_COLOR);
	}

	void setChecklist(List<RefreshChecklistService.RefreshTask> tasks)
	{
		checklist.removeAll();
		for (RefreshChecklistService.RefreshTask task : tasks)
		{
			String glyph;
			Color color;
			switch (task.getStatus())
			{
				case UPDATED:
					glyph = "✓ ";
					color = ColorScheme.PROGRESS_COMPLETE_COLOR;
					break;
				case CACHED:
					glyph = "• ";
					color = ColorScheme.LIGHT_GRAY_COLOR;
					break;
				default:
					glyph = "✕ ";
					color = ColorScheme.PROGRESS_ERROR_COLOR;
			}
			JTextArea row = textArea(glyph + task.getLabel(), color, false);
			row.setBorder(BorderFactory.createEmptyBorder(2, 0, 2, 0));
			checklist.add(row);
		}
		checklist.revalidate();
		checklist.repaint();
	}

	private static JButton button(String text, Runnable action)
	{
		JButton button = new JButton(text);
		button.addActionListener(event -> action.run());
		return button;
	}

	private static JTextArea textArea(String text, Color color, boolean centered)
	{
		JTextArea area = new JTextArea(text);
		area.setEditable(false);
		area.setFocusable(false);
		area.setOpaque(false);
		area.setLineWrap(true);
		area.setWrapStyleWord(true);
		area.setForeground(color);
		area.setFont(new JLabel().getFont());
		area.setColumns(20);
		area.setAlignmentX(centered ? CENTER_ALIGNMENT : LEFT_ALIGNMENT);
		setText(area, text);
		if (centered)
		{
			area.setComponentOrientation(java.awt.ComponentOrientation.LEFT_TO_RIGHT);
		}
		return area;
	}

	private static void setText(JTextArea area, String text)
	{
		int rows = Math.max(1, Math.min(4, (text.length() + 27) / 28));
		area.setRows(rows);
		area.setText(text);
		area.setPreferredSize(new Dimension(205, rows * 18 + 6));
		area.setMinimumSize(new Dimension(0, rows * 18 + 6));
		area.setMaximumSize(new Dimension(Integer.MAX_VALUE, rows * 18 + 6));
	}
}
