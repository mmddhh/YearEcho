package top.ctnstudio.yearecho.client.decoration;

import top.ctnstudio.yearecho.common.decoration.Ink;

final class TextFrame {
	private static final int HANDLE_REACH = 6;
	final double centerX;
	final double centerY;
	final double radians;
	final int halfWidth;
	final int halfHeight;

	TextFrame(PixelCanvas canvas, double left, double top, double scale, int viewportWidth, int viewportHeight) {
		var layer = canvas.layer();
		double ratio = scale / Ink.SIZE;
		centerX = left + layer.centerX * ratio;
		centerY = top + layer.centerY * ratio;
		radians = Math.toRadians(layer.rotation);
		double w = canvas.textBounds().width() * ratio * 0.5 + 5;
		double h = canvas.textBounds().height() * ratio * 0.5 + 5;
		double cos = Math.abs(Math.cos(radians));
		double sin = Math.abs(Math.sin(radians));
		double fit = Math.min(1, Math.min((viewportWidth - 16) / (2 * (w * cos + h * sin)),
				(viewportHeight - 16) / (2 * (h * cos + w * sin))));
		halfWidth = Math.max(10, (int) Math.round(w * fit));
		halfHeight = Math.max(10, (int) Math.round(h * fit));
	}

	boolean corner(double mouseX, double mouseY) {
		double deltaX = mouseX - centerX;
		double deltaY = mouseY - centerY;
		double cosine = Math.cos(radians);
		double sine = Math.sin(radians);
		double localX = Math.abs(deltaX * cosine + deltaY * sine);
		double localY = Math.abs(deltaY * cosine - deltaX * sine);
		return Math.abs(localX - halfWidth) <= HANDLE_REACH && Math.abs(localY - halfHeight) <= HANDLE_REACH;
	}

	double angle(double mouseX, double mouseY) {
		return Math.toDegrees(Math.atan2(mouseY - centerY, mouseX - centerX));
	}
}
