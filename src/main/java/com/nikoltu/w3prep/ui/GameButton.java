package com.nikoltu.w3prep.ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

import javax.swing.BorderFactory;
import javax.swing.JButton;

/**
 * A button as the launcher draws it: the next step is blue with a gold label, the others black with a bronze edge,
 * and a disabled one dark grey. Square, with a 2 px edge.
 */
final class GameButton extends JButton {
	private static final long serialVersionUID = 1L;
	private final boolean next;

	GameButton(final String text, final boolean next, final float size, final int padY, final int padX) {
		super(text);
		this.next = next;
		setFont(Theme.serif(size));
		setContentAreaFilled(false);
		setFocusPainted(false);
		setBorderPainted(false);
		setOpaque(false);
		setRolloverEnabled(true);
		setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		setBorder(BorderFactory.createEmptyBorder(padY, padX, padY, padX));
	}

	@Override
	protected void paintComponent(final Graphics graphics) {
		final Graphics2D g = (Graphics2D) graphics.create();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
		final int w = getWidth();
		final int h = getHeight();
		final boolean hover = getModel().isRollover() && isEnabled();
		final boolean pressed = getModel().isPressed() && isEnabled();
		final Color edge;
		if (!isEnabled()) {
			g.setColor(Theme.PANEL_2);
			g.fillRect(0, 0, w, h);
			edge = Theme.RULE;
		} else if (this.next) {
			final Color top = pressed ? Theme.BLUE_BOTTOM : (hover ? new Color(0x1E30B8) : Theme.BLUE_TOP);
			final Color bottom = pressed ? Theme.BLUE_TOP : Theme.BLUE_BOTTOM;
			g.setPaint(new GradientPaint(0, 0, top, 0, h, bottom));
			g.fillRect(0, 0, w, h);
			edge = hover ? new Color(0x5A6CE0) : Theme.BLUE_EDGE;
		} else {
			g.setColor(pressed ? Theme.GOLD_WASH : (hover ? new Color(0x0E0D0A) : Theme.PANEL));
			g.fillRect(0, 0, w, h);
			edge = hover ? Theme.GOLD : Theme.BRONZE;
		}
		g.setColor(edge);
		g.setStroke(new BasicStroke(2f));
		g.drawRect(1, 1, w - 2, h - 2);
		if (hasFocus() && isEnabled()) {
			g.setColor(new Color(0x80E8C76A, true));
			g.setStroke(new BasicStroke(1f));
			g.drawRect(3, 3, w - 7, h - 7);
		}
		g.dispose();
		super.paintComponent(graphics);
	}

	@Override
	public Color getForeground() {
		if (!isEnabled()) {
			return Theme.DIM;
		}
		return (getModel() != null) && getModel().isRollover() ? Theme.GOLD_HI : Theme.GOLD;
	}
}
