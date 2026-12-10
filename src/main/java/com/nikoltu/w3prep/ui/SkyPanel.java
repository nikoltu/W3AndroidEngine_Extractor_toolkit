package com.nikoltu.w3prep.ui;

import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LayoutManager;
import java.awt.MultipleGradientPaint;
import java.awt.RadialGradientPaint;
import java.awt.geom.Point2D;

import javax.swing.JPanel;

/** The launcher's background: a dark blue glow above the middle that fades to black at the edges. */
public final class SkyPanel extends JPanel {
	private static final long serialVersionUID = 1L;

	public SkyPanel(final LayoutManager layout) {
		super(layout);
		setOpaque(true);
		setBackground(Theme.GROUND);
	}

	@Override
	protected void paintComponent(final Graphics graphics) {
		final Graphics2D g = (Graphics2D) graphics.create();
		final int w = getWidth();
		final int h = getHeight();
		final float radius = Math.max(1, Math.max(w, h) * 0.75f);
		g.setPaint(new RadialGradientPaint(new Point2D.Float(w * 0.5f, h * 0.3f), radius, new float[] { 0f, 0.5f, 1f },
				new java.awt.Color[] { Theme.SKY_TOP, Theme.SKY_MIDDLE, Theme.SKY_EDGE },
				MultipleGradientPaint.CycleMethod.NO_CYCLE));
		g.fillRect(0, 0, w, h);
		g.dispose();
	}
}
