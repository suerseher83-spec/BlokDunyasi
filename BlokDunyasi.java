import javax.microedition.midlet.MIDlet;
import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Display;
import javax.microedition.lcdui.Font;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;
import javax.microedition.lcdui.game.GameCanvas;

public class BlokDunyasi extends MIDlet {
    private DunyaEkrani ekran;

    protected void startApp() {
        if (ekran == null) {
            ekran = new DunyaEkrani();
            Display.getDisplay(this).setCurrent(ekran);
            ekran.baslat();
        }
    }

    protected void pauseApp() {}

    protected void destroyApp(boolean unconditional) {
        if (ekran != null) ekran.durdur();
    }
}

class DunyaEkrani extends GameCanvas implements Runnable {
    private volatile boolean calisiyor;
    private int w, h;

    // 8x8 taban, 6 kat yükseklik
    private static final int NX = 8, NY = 8, NZ = 6;
    private byte[][][] dunya = new byte[NX][NY][NZ];

    // Blok tipleri: 0=Bos, 1=Cimen, 2=Toprak, 3=Tas, 4=Odun
    private Image[] blokResim = new Image[5];
    private static final String[] BLOK_AD = {"", "CIMEN", "TOPRAK", "TAS", "ODUN"};
    private int seciliBlok = 1;

    // Steve konumu ve yönü (0:+X, 1:-X, 2:+Y, 3:-Y)
    private int steveX = 3, steveY = 3, steveZ = 2;
    private int bakisYon = 0;
    private int hedefOffsetZ = 0; // -1, 0, +1
    private int adimSayac = 0;

    // İzometrik küp boyutu (28x28 piksel)
    private static final int TW = 28, TH = 28;
    private int originX, originY;

    private Font kucukFont = Font.getFont(Font.FACE_SYSTEM, Font.STYLE_BOLD, Font.SIZE_SMALL);

    public DunyaEkrani() {
        super(false);
        setFullScreenMode(true);
    }

    public void baslat() {
        w = getWidth();
        h = getHeight();
        originX = w / 2 - TW / 2;
        originY = h / 2 - 20;

        // 3D görünümlü 2D küp görsellerini bellekte üret (şeffaf kenarlı)
        blokResim[1] = kupUret(0xFF44AA33, 0xFF7A5230, 0xFF5C3D22); // Çimen
        blokResim[2] = kupUret(0xFF8B5A2B, 0xFF734820, 0xFF593616); // Toprak
        blokResim[3] = kupUret(0xFF999999, 0xFF777777, 0xFF555555); // Taş
        blokResim[4] = kupUret(0xFFAA7744, 0xFF885522, 0xFF663D14); // Odun

        dunyaOlustur();
        calisiyor = true;
        new Thread(this).start();
    }

    public void durdur() {
        calisiyor = false;
    }

    private void dunyaOlustur() {
        for (int x = 0; x < NX; x++) {
            for (int y = 0; y < NY; y++) {
                dunya[x][y][0] = 3; // Alt kat taş
                dunya[x][y][1] = 1; // Üst kat çimen
            }
        }
        // Örnek ağaç ve taş tepe
        dunya[1][2][2] = 4;
        dunya[1][2][3] = 4;
        dunya[1][2][4] = 1;
        dunya[5][4][2] = 3;
        dunya[6][4][2] = 3;
    }

    private Image kupUret(int ustRenk, int solRenk, int sagRenk) {
        int[] rgb = new int[TW * TH];
        for (int py = 0; py < TH; py++) {
            for (int px = 0; px < TW; px++) {
                int dx = px - 14;
                int absDx = dx < 0 ? -dx : dx;
                int dy = py - 7;
                int absDy = dy < 0 ? -dy : dy;

                int renk = 0x00000000;
                if (absDx * 7 + absDy * 14 <= 98) {
                    renk = ustRenk;
                    if (((px + py) & 3) == 0) renk = koyult(renk, 12);
                } else if (px >= 0 && px < 14) {
                    int ustSinir = 7 + px / 2;
                    int altSinir = ustSinir + 14;
                    if (py > ustSinir && py <= altSinir) {
                        renk = solRenk;
                        if (((px * 3 + py) & 3) == 0) renk = koyult(renk, 10);
                    }
                } else if (px >= 14 && px < TW) {
                    int ustSinir = 7 + (27 - px) / 2;
                    int altSinir = ustSinir + 14;
                    if (py > ustSinir && py <= altSinir) {
                        renk = sagRenk;
                        if (((px + py * 2) & 3) == 0) renk = koyult(renk, 10);
                    }
                }
                rgb[py * TW + px] = renk;
            }
        }
        return Image.createRGBImage(rgb, TW, TH, true);
    }

    private int koyult(int argb, int miktar) {
        int r = ((argb >> 16) & 0xFF) - miktar;
        int g = ((argb >> 8) & 0xFF) - miktar;
        int b = (argb & 0xFF) - miktar;
        if (r < 0) r = 0;
        if (g < 0) g = 0;
        if (b < 0) b = 0;
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private void yuru(int dx, int dy, int yeniYon) {
        bakisYon = yeniYon;
        int nx = steveX + dx;
        int ny = steveY + dy;
        if (nx < 0 || nx >= NX || ny < 0 || ny >= NY) return;

        if (dunya[nx][ny][steveZ] == 0) {
            steveX = nx;
            steveY = ny;
            adimSayac++;
            // Altı boşsa düş
            while (steveZ > 0 && dunya[steveX][steveY][steveZ - 1] == 0) {
                steveZ--;
            }
        } else if (steveZ + 1 < NZ && dunya[nx][ny][steveZ + 1] == 0) {
            // 1 blok yüksekliğe otomatik zıpla/çık
            steveX = nx;
            steveY = ny;
            steveZ++;
            adimSayac++;
        }
    }

    private int getHedefX() {
        int hx = steveX;
        if (bakisYon == 0) hx++;
        else if (bakisYon == 1) hx--;
        if (hx < 0) hx = 0;
        if (hx >= NX) hx = NX - 1;
        return hx;
    }

    private int getHedefY() {
        int hy = steveY;
        if (bakisYon == 2) hy++;
        else if (bakisYon == 3) hy--;
        if (hy < 0) hy = 0;
        if (hy >= NY) hy = NY - 1;
        return hy;
    }

    private int getHedefZ() {
        int hz = steveZ + hedefOffsetZ;
        if (hz < 0) hz = 0;
        if (hz >= NZ) hz = NZ - 1;
        return hz;
    }

    protected void keyPressed(int keyCode) {
        int action = getGameAction(keyCode);

        if (keyCode == Canvas.KEY_NUM6 || action == Canvas.RIGHT) {
            yuru(1, 0, 0);
        } else if (keyCode == Canvas.KEY_NUM4 || action == Canvas.LEFT) {
            yuru(-1, 0, 1);
        } else if (keyCode == Canvas.KEY_NUM8 || action == Canvas.DOWN) {
            yuru(0, 1, 2);
        } else if (keyCode == Canvas.KEY_NUM2 || action == Canvas.UP) {
            yuru(0, -1, 3);
        } else if (keyCode == Canvas.KEY_STAR || keyCode == Canvas.KEY_NUM1) {
            if (hedefOffsetZ > -1) hedefOffsetZ--;
        } else if (keyCode == Canvas.KEY_POUND || keyCode == Canvas.KEY_NUM3) {
            if (hedefOffsetZ < 1) hedefOffsetZ++;
        } else if (keyCode == Canvas.KEY_NUM7) {
            seciliBlok--;
            if (seciliBlok < 1) seciliBlok = 4;
        } else if (keyCode == Canvas.KEY_NUM9) {
            seciliBlok++;
            if (seciliBlok > 4) seciliBlok = 1;
        } else if (keyCode == Canvas.KEY_NUM5 || action == Canvas.FIRE) {
            int hx = getHedefX();
            int hy = getHedefY();
            int hz = getHedefZ();
            // Steve'in tam içine blok koymayı engelle
            if (!(hx == steveX && hy == steveY && hz == steveZ)) {
                if (dunya[hx][hy][hz] == 0) {
                    dunya[hx][hy][hz] = (byte) seciliBlok;
                } else {
                    dunya[hx][hy][hz] = 0;
                }
            }
        }
    }

    public void run() {
        Graphics g = getGraphics();
        while (calisiyor) {
            long t0 = System.currentTimeMillis();
            ciz(g);
            flushGraphics();

            // Bilerek ~12 FPS (80 ms)
            long gecen = System.currentTimeMillis() - t0;
            if (gecen < 80) {
                try {
                    Thread.sleep(80 - gecen);
                } catch (InterruptedException e) {}
            }
        }
    }

    private void steveCiz(Graphics g, int sx, int sy) {
        int cx = sx + TW / 2;
        int tabanY = sy + 16; // Altındaki bloğun üst yüzeyi
        int adim = (adimSayac & 1) == 0 ? 1 : -1;

        // Gölge
        g.setColor(0x224422);
        g.fillRect(cx - 5, tabanY - 1, 10, 3);

        // Bacaklar (koyu mavi pantolon)
        g.setColor(0x223399);
        g.fillRect(cx - 4, tabanY - 9 + (adim > 0 ? 0 : 1), 3, 9);
        g.fillRect(cx + 1, tabanY - 9 + (adim > 0 ? 1 : 0), 3, 9);

        // Gövde (turkuaz tişört)
        g.setColor(0x00AAAA);
        g.fillRect(cx - 5, tabanY - 18, 10, 9);

        // Kollar
        g.setColor(0xD2A077);
        g.fillRect(cx - 7, tabanY - 17, 2, 7);
        g.fillRect(cx + 5, tabanY - 17, 2, 7);

        // Kafa (ten rengi) ve saç
        g.setColor(0xD2A077);
        g.fillRect(cx - 4, tabanY - 26, 8, 8);
        g.setColor(0x4A2E14);
        g.fillRect(cx - 4, tabanY - 26, 8, 3);

        // Yönüne göre gözler
        g.setColor(0x111166);
        if (bakisYon == 0 || bakisYon == 2) {
            g.fillRect(cx - 2, tabanY - 22, 2, 2);
            g.fillRect(cx + 1, tabanY - 22, 2, 2);
        }
    }

    private void ciz(Graphics g) {
        // Gökyüzü
        g.setColor(0x66BBFF);
        g.fillRect(0, 0, w, h);

        int hx = getHedefX();
        int hy = getHedefY();
        int hz = getHedefZ();

        // Arkadan öne (Painter algoritması) çizim
        for (int z = 0; z < NZ; z++) {
            for (int x = 0; x < NX; x++) {
                for (int y = 0; y < NY; y++) {
                    int sx = originX + (x - y) * 13;
                    int sy = originY + (x + y) * 6 - z * 13;

                    byte tip = dunya[x][y][z];
                    if (tip > 0) {
                        g.drawImage(blokResim[tip], sx, sy, Graphics.TOP | Graphics.LEFT);
                    }

                    if (x == steveX && y == steveY && z == steveZ) {
                        steveCiz(g, sx, sy);
                    }

                    if (x == hx && y == hy && z == hz) {
                        g.setColor(0xFFFF00);
                        g.drawRect(sx + 1, sy + 1, TW - 3, TH - 3);
                    }
                }
            }
        }

        // Üst bilgi çubuğu
        g.setColor(0x000000);
        g.fillRect(0, 0, w, 22);
        g.setColor(0xFFFFFF);
        g.setFont(kucukFont);
        g.drawString("BLOK:" + BLOK_AD[seciliBlok] + " (7/9)", 5, 4, Graphics.TOP | Graphics.LEFT);
        g.drawString("KAT:" + hz, w - 5, 4, Graphics.TOP | Graphics.RIGHT);

        // Alt tuş rehberi
        g.setColor(0x000000);
        g.fillRect(0, h - 18, w, 18);
        g.setColor(0xDDDDDD);
        g.drawString("5/OK:Koy-Kir  */#:Kat", w / 2, h - 15, Graphics.TOP | Graphics.HCENTER);
    }
}
