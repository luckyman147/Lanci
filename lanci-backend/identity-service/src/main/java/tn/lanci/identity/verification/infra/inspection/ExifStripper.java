package tn.lanci.identity.verification.infra.inspection;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import org.springframework.stereotype.Component;
import tn.lanci.identity.verification.domain.document.FileType;

/**
 * A phone photo carries the place and the device it was taken with. Writing the pixels again to a
 * fresh file keeps the picture and drops every metadata block. PDFs are left as sent.
 */
@Component
public class ExifStripper {

  private static final float JPEG_QUALITY = 0.92f;

  public byte[] strip(byte[] original, FileType type) {
    if (!type.isImage()) {
      return original;
    }
    try {
      BufferedImage image = ImageIO.read(new ByteArrayInputStream(original));
      if (image == null) {
        return original;
      }
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      if (type == FileType.PNG) {
        ImageIO.write(image, "png", out);
        return out.toByteArray();
      }
      BufferedImage rgb = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);
      rgb.createGraphics().drawImage(image, 0, 0, null);
      ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
      ImageWriteParam param = writer.getDefaultWriteParam();
      param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
      param.setCompressionQuality(JPEG_QUALITY);
      try (var stream = new MemoryCacheImageOutputStream(out)) {
        writer.setOutput(stream);
        writer.write(null, new IIOImage(rgb, null, null), param);
      } finally {
        writer.dispose();
      }
      return out.toByteArray();
    } catch (IOException e) {
      throw new IllegalStateException("Could not clean the image", e);
    }
  }
}
