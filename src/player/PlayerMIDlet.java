package player;

import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Command;
import javax.microedition.lcdui.CommandListener;
import javax.microedition.lcdui.Display;
import javax.microedition.lcdui.Displayable;
import javax.microedition.lcdui.Font;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.TextBox;
import javax.microedition.midlet.MIDlet;

/**
 * Radio for the Samsung GT-B2710.
 *
 * The station list is compiled from res/stations.txt as the default and
 * can be edited on the phone; edits are kept in RecordStore.  The
 * background is a gradient in the colour of the selected station.
 * Playback lives in Engine.
 */
public class PlayerMIDlet extends MIDlet implements CommandListener,
        Engine.Listener {

    private Display display;
    private ScreenCanvas canvas;
    private TextBox urlBox;
    private TextBox listBox;
    private Command cmdStop;
    private Command cmdList;
    private Command cmdReset;
    private Command cmdFiles;
    private Command cmdUrl;
    private Command cmdExit;
    private Command cmdOk;
    private Command cmdBack;

    private Engine engine;
    private Stations list;
    private String url = "";
    private int selected;
    private int top;
    private int playingIndex = -1;
    private boolean active;
    private String status = "Вверх/вниз: выбор, ОК: играть";
    private boolean destroyed;
    private boolean paused;

    protected void startApp() {
        paused = false;
        if (display == null) {
            list = Store.load();
            if (list == null || list.names.length == 0) {
                list = Stations.defaults();
            }
            if (list.urls.length > 0) {
                url = list.urls[0];
            }
            display = Display.getDisplay(this);

            cmdStop = new Command("Стоп", Command.SCREEN, 1);
            cmdList = new Command("Список", Command.SCREEN, 2);
            cmdReset = new Command("Сброс", Command.SCREEN, 3);
            cmdUrl = new Command("Адрес", Command.SCREEN, 4);
            cmdFiles = new Command("Файлы", Command.SCREEN, 5);
            cmdExit = new Command("Выход", Command.EXIT, 6);
            cmdOk = new Command("OK", Command.OK, 1);
            cmdBack = new Command("Отмена", Command.BACK, 2);

            canvas = new ScreenCanvas();
            canvas.addCommand(cmdStop);
            canvas.addCommand(cmdList);
            canvas.addCommand(cmdReset);
            canvas.addCommand(cmdUrl);
            canvas.addCommand(cmdFiles);
            canvas.addCommand(cmdExit);
            canvas.setCommandListener(this);
        }
        display.setCurrent(canvas);
    }

    protected void pauseApp() {
        /*
         * Threads keep running while a MIDlet is paused, so the radio
         * continues, like the phone's built-in player.
         */
        paused = true;
    }

    protected void destroyApp(boolean unconditional) {
        destroyed = true;
        stopPlayback();
    }

    public void commandAction(Command c, Displayable d) {
        if (c == cmdExit) {
            destroyed = true;
            stopPlayback();
            notifyDestroyed();
        } else if (c == cmdStop) {
            stopPlayback();
            status = "Остановлено";
            canvas.repaint();
        } else if (c == cmdList) {
            editList();
        } else if (c == cmdReset) {
            resetList();
        } else if (c == cmdFiles) {
            checkFiles();
        } else if (c == cmdUrl) {
            editUrl();
        } else if (d == listBox) {
            if (c == cmdOk) {
                applyList();
            } else {
                display.setCurrent(canvas);
            }
        } else if (d == urlBox) {
            if (c == cmdOk) {
                String s = trim(urlBox.getString());
                if (s != null && s.length() > 0) {
                    if (s.indexOf("://") < 0) {
                        s = S.s("http://", s);
                    }
                    url = s;
                    playingIndex = -1;
                    display.setCurrent(canvas);
                    playCurrent();
                } else {
                    display.setCurrent(canvas);
                }
            } else {
                display.setCurrent(canvas);
            }
        }
    }

    public void engineStatus(Engine source, String text) {
        if (source != engine || destroyed || paused || display == null) {
            return;
        }
        final Engine from = source;
        final String msg = text;
        display.callSerially(new Runnable() {
            public void run() {
                if (from != engine) {
                    return;
                }
                status = msg;
                if (msg != null && (msg.startsWith("ОШИБКА")
                        || msg.equals("Поток завершён"))) {
                    active = false;
                }
                if (canvas != null) {
                    canvas.repaint();
                }
            }
        });
    }

    private void editUrl() {
        urlBox = new TextBox("Адрес потока (порт 80)", url, 300, 0);
        urlBox.addCommand(cmdOk);
        urlBox.addCommand(cmdBack);
        urlBox.setCommandListener(this);
        display.setCurrent(urlBox);
    }

    private void editList() {
        listBox = new TextBox("Станции: Имя|Адрес|Цвет", list.text(),
                4000, 0);
        listBox.addCommand(cmdOk);
        listBox.addCommand(cmdBack);
        listBox.setCommandListener(this);
        display.setCurrent(listBox);
    }

    private void applyList() {
        Stations parsed = Stations.parse(listBox.getString());
        if (parsed.names.length == 0) {
            status = "Список пуст - не сохранён";
            display.setCurrent(canvas);
            canvas.repaint();
            return;
        }
        list = parsed;
        boolean saved = Store.save(list);
        selected = 0;
        top = 0;
        playingIndex = -1;
        if (!active && list.urls.length > 0) {
            url = list.urls[0];
        }
        status = saved ? S.s("Список сохранён: ", list.names.length)
                : "Список не сохранён (RecordStore)";
        display.setCurrent(canvas);
        canvas.repaint();
    }

    private void resetList() {
        Store.reset();
        list = Stations.defaults();
        selected = 0;
        top = 0;
        playingIndex = -1;
        if (!active && list.urls.length > 0) {
            url = list.urls[0];
        }
        status = "Список восстановлен по умолчанию";
        canvas.repaint();
    }

    private void checkFiles() {
        status = "Проверяю файловый API...";
        canvas.repaint();
        new Thread() {
            public void run() {
                final String result = FileCheck.result();
                if (display == null || destroyed) {
                    return;
                }
                display.callSerially(new Runnable() {
                    public void run() {
                        status = result;
                        if (canvas != null) {
                            canvas.repaint();
                        }
                    }
                });
            }
        }.start();
    }

    private void playSelected(int index) {
        if (index < 0 || index >= list.urls.length) {
            return;
        }
        selected = index;
        playingIndex = index;
        url = list.urls[index];
        playCurrent();
    }

    private void playCurrent() {
        stopPlayback();
        status = "Подключение...";
        active = true;
        if (canvas != null) {
            canvas.repaint();
        }
        engine = new Engine(this, url);
        engine.start();
    }

    private void stopPlayback() {
        Engine e = engine;
        engine = null;
        active = false;
        if (e != null) {
            e.stop();
        }
    }

    private void move(int delta) {
        int count = list.urls.length;
        if (count == 0) {
            return;
        }
        selected += delta;
        if (selected < 0) {
            selected = count - 1;
        } else if (selected >= count) {
            selected = 0;
        }
        status = S.s("Выбрано: ", list.names[selected]);
        canvas.repaint();
    }

    private void handleKey(int keyCode, int action) {
        int count = list.urls.length;
        if (action == Canvas.UP || keyCode == -1) {
            move(-1);
            return;
        }
        if (action == Canvas.DOWN || keyCode == -2) {
            move(1);
            return;
        }
        if (action == Canvas.FIRE || keyCode == -5 || keyCode == 10) {
            playSelected(selected);
            return;
        }
        if (keyCode >= Canvas.KEY_NUM1 && keyCode <= Canvas.KEY_NUM9) {
            int index = keyCode - Canvas.KEY_NUM1;
            if (index < count) {
                playSelected(index);
            }
        } else if (keyCode == Canvas.KEY_NUM0) {
            stopPlayback();
            status = "Остановлено";
            canvas.repaint();
        } else if (keyCode == Canvas.KEY_STAR) {
            editUrl();
        } else if (keyCode == Canvas.KEY_POUND) {
            if (count > 0) {
                playSelected((selected + 1) % count);
            }
        }
    }

    private int stationColor() {
        if (selected >= 0 && selected < list.colors.length) {
            return list.colors[selected];
        }
        return 0x1E3A8A;
    }

    private String headerTitle() {
        if (list.names.length == 0) {
            return "Нет станций";
        }
        return S.s(S.s("", selected + 1), S.s(". ", list.names[selected]));
    }

    private String rowText(int i) {
        return S.s(S.s("", i + 1), S.s(".  ", list.names[i]));
    }

    private class ScreenCanvas extends Canvas {
        protected void paint(Graphics g) {
            int w = getWidth();
            int h = getHeight();
            int color = stationColor();

            gradient(g, w, h, mix(color, 0xFFFFFF, 1, 8),
                    mix(color, 0x05070D, 3, 4));

            Font titleFont = Font.getFont(Font.FACE_SYSTEM, Font.STYLE_BOLD,
                    Font.SIZE_MEDIUM);
            Font small = Font.getFont(Font.FACE_SYSTEM, Font.STYLE_PLAIN,
                    Font.SIZE_SMALL);
            int th = titleFont.getHeight();
            int sh = small.getHeight();
            int headerH = th + sh + 12;
            int footerH = sh * 2 + 8;
            int statusH = sh + 6;

            /* Title and mode. */
            g.setFont(titleFont);
            g.setColor(0xFFFFFF);
            g.drawString(fit(headerTitle(), titleFont, w - 8), 4, 4,
                    Graphics.TOP | Graphics.LEFT);
            g.setFont(small);
            g.setColor(0xD7DEEA);
            String mode = active ? "играет" : "выбор станции";
            g.drawString(S.s("РАДИО  -  ", mode), 4, 4 + th + 2,
                    Graphics.TOP | Graphics.LEFT);
            g.setColor(mix(color, 0xFFFFFF, 1, 2));
            g.fillRect(0, headerH - 1, w, 1);

            /* Scrolling station list. */
            Font listFont = Font.getFont(Font.FACE_SYSTEM, Font.STYLE_PLAIN,
                    Font.SIZE_SMALL);
            int listTop = headerH + 2;
            int listBottom = h - footerH - statusH;
            int rowH = listFont.getHeight() + 6;
            int rows = (listBottom - listTop) / rowH;
            if (rows < 1) {
                rows = 1;
            }
            int count = list.names.length;
            if (count > 0) {
                if (selected < top) {
                    top = selected;
                }
                if (selected >= top + rows) {
                    top = selected - rows + 1;
                }
                if (top > count - rows) {
                    top = count - rows;
                }
                if (top < 0) {
                    top = 0;
                }
            }

            g.setFont(listFont);
            for (int r = 0; r < rows; r++) {
                int i = top + r;
                if (i >= count) {
                    break;
                }
                int y = listTop + r * rowH;
                boolean sel = i == selected;
                if (sel) {
                    g.setColor(mix(color, 0xFFFFFF, 1, 4));
                    g.fillRect(2, y, w - 4, rowH - 2);
                }
                if (active && i == playingIndex) {
                    g.setColor(0x22C55E);
                    g.fillRect(2, y, 3, rowH - 2);
                }
                g.setColor(sel ? 0xFFFFFF : 0xD7DEEA);
                g.drawString(fit(rowText(i), listFont, w - 16), 9,
                        y + (rowH - listFont.getHeight()) / 2,
                        Graphics.TOP | Graphics.LEFT);
            }

            /* Status line. */
            g.setFont(small);
            g.setColor(0xFFE082);
            g.drawString(fit(status, small, w - 8), 4, listBottom + 2,
                    Graphics.TOP | Graphics.LEFT);

            /* Footer. */
            int fy = h - footerH;
            g.setColor(0x070A11);
            g.fillRect(0, fy, w, footerH);
            g.setColor(0x9AA6B8);
            g.drawString(fit("Вверх/вниз: выбор, ОК: играть",
                    small, w - 8), 4, fy + 2,
                    Graphics.TOP | Graphics.LEFT);
            g.drawString(fit("1-9 быстрый  0 стоп  # след.  * адрес",
                    small, w - 8), 4, fy + 2 + sh,
                    Graphics.TOP | Graphics.LEFT);
        }

        protected void keyPressed(int keyCode) {
            int action = 0;
            try {
                action = getGameAction(keyCode);
            } catch (Throwable e) {
            }
            handleKey(keyCode, action);
        }
    }

    private static void gradient(Graphics g, int w, int h, int top,
            int bottom) {
        int bands = 24;
        for (int i = 0; i < bands; i++) {
            g.setColor(mix(top, bottom, i, bands - 1));
            int y0 = i * h / bands;
            int y1 = (i + 1) * h / bands;
            g.fillRect(0, y0, w, y1 - y0 + 1);
        }
    }

    private static int mix(int a, int b, int num, int den) {
        if (den == 0) {
            return a;
        }
        int ar = (a >> 16) & 0xFF;
        int ag = (a >> 8) & 0xFF;
        int ab = a & 0xFF;
        int br = (b >> 16) & 0xFF;
        int bg = (b >> 8) & 0xFF;
        int bb = b & 0xFF;
        int r = ar + ((br - ar) * num) / den;
        int gg = ag + ((bg - ag) * num) / den;
        int bl = ab + ((bb - ab) * num) / den;
        return (r << 16) | (gg << 8) | bl;
    }

    private static String trim(String s) {
        if (s == null) {
            return null;
        }
        int a = 0;
        int b = s.length();
        while (a < b && s.charAt(a) <= ' ') {
            a++;
        }
        while (b > a && s.charAt(b - 1) <= ' ') {
            b--;
        }
        return s.substring(a, b);
    }

    private static String fit(String s, Font f, int width) {
        if (s == null) {
            return "";
        }
        if (f.stringWidth(s) <= width) {
            return s;
        }
        int n = s.length();
        while (n > 1 && f.stringWidth(S.s(s.substring(0, n), "..")) > width) {
            n--;
        }
        return S.s(s.substring(0, n), "..");
    }
}
