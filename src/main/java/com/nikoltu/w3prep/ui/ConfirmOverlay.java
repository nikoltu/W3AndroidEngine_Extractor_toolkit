package com.nikoltu.w3prep.ui;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.GridBagLayout;
import java.awt.event.MouseAdapter;

import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JRootPane;
import javax.swing.SwingUtilities;

final class ConfirmOverlay extends JPanel {
	private static final long serialVersionUID = 1L;
	private final JRootPane root;

	ConfirmOverlay(final JRootPane root) {
		super(new GridBagLayout());
		this.root = root;
		setOpaque(false);
		addMouseListener(new MouseAdapter() {
		});
	}

	void ask(final String title, final String text, final String keepLabel, final String stopLabel,
			final Runnable onStop) {
		removeAll();
		final RoundPanel card = new RoundPanel(new ColumnLayout(10), Theme.PANEL, Theme.BRONZE, 0, 16, 20) {
			private static final long serialVersionUID = 1L;

			@Override
			public Dimension getPreferredSize() {
				if (getWidth() != 440) {
					setSize(440, Math.max(1, getHeight()));
				}
				return new Dimension(440, super.getPreferredSize().height);
			}
		};
		card.add(Ui.label(title, Theme.serif(18f), Theme.GOLD));
		card.add(Ui.text(text, Theme.SOFT));
		final JButton keep = Ui.primary(keepLabel);
		keep.setFont(Theme.serif(14f));
		final JButton stop = Ui.button(stopLabel);
		keep.addActionListener(e -> close());
		stop.addActionListener(e -> {
			close();
			onStop.run();
		});
		card.add(Ui.centered(10, keep, stop));
		add(card);
		this.root.setGlassPane(this);
		setVisible(true);
		SwingUtilities.invokeLater(keep::requestFocusInWindow);
	}

	void close() {
		setVisible(false);
	}

	@Override
	protected void paintComponent(final Graphics g) {
		g.setColor(new Color(5, 7, 10, 140));
		g.fillRect(0, 0, getWidth(), getHeight());
		super.paintComponent(g);
	}
}
