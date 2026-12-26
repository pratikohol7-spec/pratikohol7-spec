package org.stypox.dicio.util

import io.kotest.assertions.withClue
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.shouldBe
import org.stypox.dicio.util.StringUtils.contactStringDistance
import org.stypox.dicio.util.StringUtils.customStringDistance
import org.stypox.dicio.util.StringUtils.isGoodContactMatch

class IndicTextTest : StringSpec({
    "toLatin" {
        IndicText.toLatin("रमेश") shouldBe "ramesh"
        IndicText.toLatin("नाशिक") shouldBe "nashik"
        IndicText.toLatin("কলকাতা") shouldBe "kalakata"
        IndicText.toLatin("ಮೈಸೂರು") shouldBe "maisuru"
        IndicText.toLatin("Mumbai 12") shouldBe "Mumbai 12"
        IndicText.toLatin("१२") shouldBe "12"
    }

    "contacts are found regardless of the script" {
        val contacts = listOf(
            "Ramesh Patil", "Suresh Kumar", "Mummy", "Priya Sharma", "Amit Joshi", "Lakshmi",
            "Fatima Khan", "Vijay"
        )
        for ((spoken, expected) in listOf(
            "रमेश" to "Ramesh Patil", "रमेशला" to "Ramesh Patil", "ரமேஷுக்கு" to "Ramesh Patil",
            "রমেশকে" to "Ramesh Patil", "રમેશને" to "Ramesh Patil", "ਰਮੇਸ਼" to "Ramesh Patil",
            "రమేష్‌కు" to "Ramesh Patil", "ರಮೇಶ್‌ಗೆ" to "Ramesh Patil", "രമേശിനെ" to "Ramesh Patil",
            "ରମେଶଙ୍କୁ" to "Ramesh Patil", "ৰমেশক" to "Ramesh Patil", "رمیش" to "Ramesh Patil",
            "सुरेश कुमार" to "Suresh Kumar", "प्रिया" to "Priya Sharma", "अमित" to "Amit Joshi",
            "मम्मी" to "Mummy", "लक्ष्मी" to "Lakshmi", "فاطمہ" to "Fatima Khan", "विजय" to "Vijay",
        )) {
            withClue(spoken) {
                contacts.minBy { contactStringDistance(it, spoken) } shouldBe expected
                isGoodContactMatch(expected, spoken).shouldBeTrue()
            }
        }
        // names without a script difference
        isGoodContactMatch("Ramesh Patil", "ramesh").shouldBeTrue()
        isGoodContactMatch("रमेश", "रमेश").shouldBeTrue()
        isGoodContactMatch("Suresh Kumar", "Tom").shouldBeFalse()
        isGoodContactMatch("Vijay", "रमेश").shouldBeFalse()
    }

    "apps are found regardless of the script" {
        val apps = listOf(
            "WhatsApp", "YouTube", "Camera", "Chrome", "Maps", "Instagram", "Facebook", "Gmail",
            "Settings", "Phone", "Calculator", "Paytm", "PhonePe", "Telegram"
        )
        for ((spoken, expected) in listOf(
            "व्हाट्सएप" to "WhatsApp", "यूट्यूब" to "YouTube", "कैमरा" to "Camera",
            "क्रोम" to "Chrome", "फेसबुक" to "Facebook", "इंस्टाग्राम" to "Instagram",
            "பேஸ்புக்" to "Facebook", "வாட்ஸ்அப்" to "WhatsApp", "হোয়াটসঅ্যাপ" to "WhatsApp",
            "వాట్సాప్" to "WhatsApp", "واٹس ایپ" to "WhatsApp", "यूट्यूब" to "YouTube",
            "जीमेल" to "Gmail", "ಕ್ಯಾಮೆರಾ" to "Camera", "ഫേസ്ബുക്ക്" to "Facebook",
        )) {
            withClue(spoken) {
                apps.minBy { customStringDistance(spoken, it) } shouldBe expected
            }
        }
    }

    "placeNameCandidates" {
        IndicText.placeNameCandidates("Rome", "it") shouldBe listOf("Rome")
        IndicText.placeNameCandidates("पुण्यात", "mr")[1] shouldBe "पुणे"
        IndicText.placeNameCandidates("नाशिकमध्ये", "mr") shouldBe
                listOf("नाशिकमध्ये", "नाशिक", "nashik", "nashikamadhye")
        IndicText.placeNameCandidates("சென்னையில்", "ta")[1] shouldBe "சென்னை"
        IndicText.placeNameCandidates("బెంగళూరులో", "te")[1] shouldBe "బెంగళూరు"
    }
})
