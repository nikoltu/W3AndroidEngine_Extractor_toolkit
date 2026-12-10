package com.nikoltu.w3prep.ui;

import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LayoutManager;

import javax.swing.BorderFactory;
import javax.swing.JPanel;

/**
 * A filled panel with an edge. The launcher's frames are square, so the arc is no longer drawn; a bronze edge gets
 * the launcher's darker inner line.
 */
public class RoundPanel extends JPanel {
	private static final long serialVersionUID = 1L;
	private Color fill;
	private Color edge;

	public RoundPanel(final LayoutManager layout, final Color fill, final Color edge, final int arc,
			final int padY, final int padX) {
		super(layout);
		this.fill = fill;
		this.edge = edge;
		setOpaque(false);
		setBorder(BorderFactory.createEmptyBorder(padY, padX, padY, padX));
	}

	public void setColors(final Color fill, final Color edge) {
		this.fill = fill;
		this.edge = edge;
		repaint();
	}

	@Override
	protected void paintComponent(final Graphics graphics) {
		final Graphics2D g = (Graphics2D) graphics.create();
		final int w = getWidth();
		final int h = getHeight();
		if (this.fill != null) {
			g.setColor(this.fill);
			g.fillRect(0, 0, w, h);
		}
		if (this.edge != null) {
			g.setColor(this.edge);
			g.drawRect(0, 0, w - 1, h - 1);
			if (this.edge.equals(Theme.BRONZE) || this.edge.equals(Theme.GOLD)) {
				g.drawRect(1, 1, w - 3, h - 3);
				g.setColor(Theme.BRONZE_INNER);
				g.drawRect(2, 2, w - 5, h - 5);
			}
		}
		g.dispose();
		super.paintComponent(graphics);
	}
}
