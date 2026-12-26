package com.pratik.mitra;

/** Usage: javac -encoding UTF-8 -d /tmp/names app/src/main/java/com/pratik/mitra/Names.java test/NamesTest.java && java -cp /tmp/names com.pratik.mitra.NamesTest */
public class NamesTest {
    static int bad = 0, all = 0;

    static void check(String[] names, String... pairs) {
        for (int i = 0; i < pairs.length; i += 2) {
            String best = "-";
            double top = 0;
            for (String n : names) if (Names.score(pairs[i], n) > top) top = Names.score(best = n, n) > 0 ? Names.score(pairs[i], n) : top;
            all++;
            if (!best.equals(pairs[i + 1])) {
                bad++;
                System.out.println(pairs[i] + " (" + Names.latin(pairs[i]) + ") found " + best + " " + top + ", wanted " + pairs[i + 1]
                        + " " + Names.score(pairs[i], pairs[i + 1]));
            }
        }
    }

    public static void main(String[] args) {
        check(new String[]{"Ramesh Patil", "Suresh Kumar", "Mummy", "Priya Sharma", "Amit Joshi", "Lakshmi", "Fatima Khan", "Vijay", "Aai", "Baba", "Sunil"},
                "रमेश", "Ramesh Patil", "রমেশ", "Ramesh Patil", "રમેશ", "Ramesh Patil", "ਰਮੇਸ਼", "Ramesh Patil", "ரமேஷ்", "Ramesh Patil",
                "రమేష్", "Ramesh Patil", "ರಮೇಶ್", "Ramesh Patil", "രമേശ്", "Ramesh Patil", "ରମେଶ", "Ramesh Patil", "ৰমেশ", "Ramesh Patil", "رمیش", "Ramesh Patil",
                "रमेश पाटील", "Ramesh Patil", "सुरेश कुमार", "Suresh Kumar", "मम्मी", "Mummy", "प्रिया", "Priya Sharma", "अमित", "Amit Joshi", "लक्ष्मी", "Lakshmi",
                "فاطمہ", "Fatima Khan", "विजय", "Vijay", "आई", "Aai", "बाबा", "Baba", "ramesh", "Ramesh Patil", "Laxmi", "Lakshmi",
                "Tom", "-", "राहुल", "-", "me Pratik", "-", "bell", "-", "center", "-", "घ्यायचा", "-", "आला", "-", "सेंटर", "-");
        check(new String[]{"WhatsApp", "YouTube", "Camera", "Chrome", "Maps", "Instagram", "Facebook", "Gmail", "Settings", "Phone", "Calculator", "Paytm", "PhonePe", "Telegram", "Play Store"},
                "व्हाट्सएप", "WhatsApp", "व्हॉट्सॲप", "WhatsApp", "यूट्यूब", "YouTube", "कैमरा", "Camera", "कॅमेरा", "Camera", "क्रोम", "Chrome", "फेसबुक", "Facebook",
                "इंस्टाग्राम", "Instagram", "பேஸ்புக்", "Facebook", "வாட்ஸ்அப்", "WhatsApp", "হোয়াটসঅ্যাপ", "WhatsApp", "వాట్సాప్", "WhatsApp", "واٹس ایپ", "WhatsApp",
                "जीमेल", "Gmail", "ಕ್ಯಾಮೆರಾ", "Camera", "ഫേസ്ബുക്ക്", "Facebook", "કેમેરા", "Camera", "फोन पे", "PhonePe", "पेटीएम", "Paytm", "whats app", "WhatsApp",
                "business", "-", "shop", "-", "दुकान", "-", "door", "-", "source", "-");
        System.out.println(all + " names, " + bad + " wrong");
        System.exit(bad == 0 ? 0 : 1);
    }
}
