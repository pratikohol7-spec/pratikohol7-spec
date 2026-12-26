// Checks the commands that work without internet, in every language. Usage: node test/commands.test.js
const assert = require('assert');
global.window = {};
require('../app/src/main/assets/words.js');
require('../app/src/main/assets/commands.js');
const C = window.MitraCommands;
const NOW = new Date(2025, 2, 10, 13, 20); // a Monday, 1:20 pm
const A = (h, m) => ['set_alarm', { hour: h, minute: m || 0 }];
const T = s => ['set_timer', { seconds: s }];
const R = (time, text) => ['create_reminder', { time, text }];
const call = to => ['call', { to }], open = name => ['open_app', { name }];
const torch = on => ['torch', { on }], vol = percent => ['set_volume', { percent }], step = s => ['set_volume', { step: s }];
const sms = (to, text) => ['send_message', { app: 'sms', to, text }], wa = (to, text) => ['send_message', { app: 'whatsapp', to, text }];
const media = key => ['media', { key }], play = query => ['play_music', { query }], bat = ['battery', {}], page = p => ['open_settings', { page: p }];
const eq = s => s, TIME = '1:20 PM', DATE = /2025/, COIN = /^\S+$/, DICE = /[1-6]$/;

// [language, what the person says, what should happen, 'ask' if the AI should be asked first when online]
const cases = [
  ['en', 'Set an alarm for 6 in the morning', A(6)], ['en', 'wake me at 6:30 pm', A(18, 30)], ['en', 'wake me up at seven thirty am', A(7, 30)],
  ['en', 'set an alarm for half past 7 in the evening', A(19, 30)], ['en', 'set alarm for 5', A(17)], ['en', 'wake me up tomorrow at 9 am', A(9)],
  ['en', 'set a timer for 10 minutes', T(600)], ['en', 'start a timer for 1 hour 30 minutes', T(5400)], ['en', 'timer half an hour', T(1800)],
  ['en', 'remind me to drink water in 10 minutes', R('2025-03-10T13:30', 'Drink water'), 'ask'], ['en', 'remind me tomorrow at 9 am to call the bank', R('2025-03-11T09:00', 'Call the bank'), 'ask'],
  ['en', 'call Ramesh', call('Ramesh')], ['en', 'please call 98200 12345', call('9820012345')], ['en', 'open WhatsApp', open('WhatsApp')],
  ['en', 'send a message to Ramesh saying I am late', sms('Ramesh', 'I am late'), 'ask'], ['en', 'whatsapp Ramesh that I am late', wa('Ramesh', 'I am late'), 'ask'],
  ['en', 'turn on the flashlight', torch(true)], ['en', 'torch off', torch(false)], ['en', 'set volume to 40%', vol(40)], ['en', 'volume up', step(20)], ['en', 'reduce the volume by 10', step(-10)],
  ['en', "what's my battery level", bat], ['en', 'what time is it', eq(TIME)], ['en', "what's the date today", DATE], ['en', 'flip a coin', COIN], ['en', 'roll a dice', DICE],
  ['en', 'what is 25 times 4', eq('25 × 4 = 100')], ['en', '12 + 8 / 4', eq('12 + 8 ÷ 4 = 14')], ['en', 'seven minus ten', eq('7 − 10 = -3')],
  ['en', 'next song', media('next')], ['en', 'pause the music', media('pause')], ['en', 'play Arijit Singh songs', play('Arijit Singh songs')], ['en', 'turn on wifi', page('wifi')],

  ['hi', 'सुबह साढ़े छह बजे का अलार्म लगाओ', A(6, 30)], ['hi', 'कल सुबह सात बजे मुझे जगा देना', A(7)], ['hi', 'शाम 5 बजे का अलार्म लगा दो', A(17)], ['hi', 'दो बजे का अलार्म लगा दो', A(14)],
  ['hi', 'पांच मिनट का टाइमर लगा दो', T(300)], ['hi', 'डेढ़ घंटे का टाइमर लगाओ', T(5400)], ['hi', 'मुझे 5 मिनट बाद दवा लेने की याद दिलाना', R('2025-03-10T13:25', 'दवा लेने'), 'ask'],
  ['hi', 'रमेश को फोन लगाओ', call('रमेश')], ['hi', 'मम्मी को कॉल करो', call('मम्मी')], ['hi', 'सुरेश को मैसेज भेजो कि मैं दस मिनट में आ रहा हूँ', sms('सुरेश', 'मैं दस मिनट में आ रहा हूँ'), 'ask'],
  ['hi', 'व्हाट्सएप खोलो', open('व्हाट्सएप')], ['hi', 'टॉर्च चालू करो', torch(true)], ['hi', 'टॉर्च बंद कर दो', torch(false)], ['hi', 'आवाज़ 60 प्रतिशत करो', vol(60)], ['hi', 'आवाज़ बढ़ाओ', step(20)],
  ['hi', 'बैटरी कितनी है', bat], ['hi', 'कितने बजे हैं', eq(TIME)], ['hi', 'आज कौन सा दिन है', DATE], ['hi', 'एक सिक्का उछालो', COIN], ['hi', 'पांच गुणा चार कितना होता है', eq('5 × 4 = 20')],
  ['hi', 'पांच गुणा दो', eq('5 × 2 = 10')], ['hi', 'अगला गाना चलाओ', media('next')], ['hi', 'लता मंगेशकर के गाने बजाओ', play('लता मंगेशकर गाने')], ['hi', 'ब्लूटूथ चालू करो', page('bluetooth')],

  ['mr', 'सकाळी साडे सहा वाजता अलार्म लाव', A(6, 30)], ['mr', 'उद्या सकाळी सात वाजता मला उठव', A(7)], ['mr', 'दहा मिनिटांचा टायमर लाव', T(600)], ['mr', 'अर्ध्या तासाचा टायमर लावा', T(1800)],
  ['mr', 'संध्याकाळी सहा वाजता औषध घ्यायची आठवण करून दे', R('2025-03-10T18:00', 'औषध घ्यायची'), 'ask'], ['mr', 'रमेशला फोन लाव', call('रमेश')], ['mr', 'आईला कॉल कर', call('आई')],
  ['mr', 'रमेशला मेसेज पाठव की मी उशिरा येतोय', sms('रमेश', 'मी उशिरा येतोय'), 'ask'], ['mr', 'कॅमेरा उघड', open('कॅमेरा')], ['mr', 'टॉर्च बंद कर', torch(false)], ['mr', 'आवाज 50 टक्के कर', vol(50)], ['mr', 'आवाज कमी कर', step(-20)],
  ['mr', 'बॅटरी किती आहे', bat], ['mr', 'किती वाजले', eq(TIME)], ['mr', 'आज कोणता वार आहे', DATE], ['mr', 'नाणे उडवा', COIN], ['mr', 'पाच गुणिले चार किती', eq('5 × 4 = 20')], ['mr', 'पुढचे गाणे लाव', media('next')],

  ['ne', 'बिहान सात बजे अलार्म राख', A(7)], ['ne', 'पाँच मिनेटको टाइमर राख', T(300)], ['ne', 'रमेशलाई फोन गर', call('रमेश')], ['ne', 'क्यामेरा खोल', open('क्यामेरा')], ['ne', 'टर्च बन्द गर', torch(false)], ['ne', 'ब्याट्री कति छ', bat], ['ne', 'कति बज्यो', eq(TIME)],
  ['gu', 'સવારે સાડા છ વાગ્યે અલાર્મ મૂકો', A(6, 30)], ['gu', 'દસ મિનિટનું ટાઈમર મૂકો', T(600)], ['gu', 'રમેશને ફોન કરો', call('રમેશ')], ['gu', 'રમેશને મેસેજ મોકલો કે હું મોડો છું', sms('રમેશ', 'હું મોડો છું'), 'ask'], ['gu', 'કેમેરા ખોલો', open('કેમેરા')], ['gu', 'ટોર્ચ બંધ કરો', torch(false)], ['gu', 'અવાજ વધારો', step(20)], ['gu', 'બેટરી કેટલી છે', bat], ['gu', 'કેટલા વાગ્યા', eq(TIME)],
  ['bn', 'সকাল সাতটায় অ্যালার্ম দাও', A(7)], ['bn', 'সকাল সাড়ে ছয়টায় অ্যালার্ম দাও', A(6, 30)], ['bn', 'দশ মিনিটের টাইমার চালু করো', T(600)], ['bn', 'রমেশকে ফোন করো', call('রমেশ')], ['bn', 'ক্যামেরা খোলো', open('ক্যামেরা')], ['bn', 'টর্চ বন্ধ করো', torch(false)], ['bn', 'আওয়াজ বাড়াও', step(20)], ['bn', 'ব্যাটারি কত আছে', bat], ['bn', 'এখন কটা বাজে', eq(TIME)],
  ['as', 'ৰাতিপুৱা সাত বজাত এলাৰ্ম লগাওক', A(7)], ['as', 'দহ মিনিটৰ টাইমাৰ লগাওক', T(600)], ['as', 'ৰমেশলৈ ফোন কৰক', call('ৰমেশ')], ['as', 'কেমেৰা খোলক', open('কেমেৰা')], ['as', 'টৰ্চ বন্ধ কৰক', torch(false)], ['as', 'বেটাৰি কিমান আছে', bat], ['as', 'কিমান বাজিছে', eq(TIME)],
  ['pa', 'ਸਵੇਰੇ ਸਾਢੇ ਛੇ ਵਜੇ ਦਾ ਅਲਾਰਮ ਲਗਾਓ', A(6, 30)], ['pa', 'ਦਸ ਮਿੰਟ ਦਾ ਟਾਈਮਰ ਲਗਾਓ', T(600)], ['pa', 'ਰਮੇਸ਼ ਨੂੰ ਫ਼ੋਨ ਲਗਾਓ', call('ਰਮੇਸ਼')], ['pa', 'ਕੈਮਰਾ ਖੋਲ੍ਹੋ', open('ਕੈਮਰਾ')], ['pa', 'ਟਾਰਚ ਬੰਦ ਕਰੋ', torch(false)], ['pa', 'ਬੈਟਰੀ ਕਿੰਨੀ ਹੈ', bat], ['pa', 'ਕਿੰਨੇ ਵਜੇ ਹਨ', eq(TIME)],
  ['ur', 'صبح ساڑھے چھ بجے کا الارم لگاؤ', A(6, 30)], ['ur', 'دس منٹ کا ٹائمر لگا دو', T(600)], ['ur', 'رمیش کو فون لگاؤ', call('رمیش')], ['ur', 'کیمرہ کھولو', open('کیمرہ')], ['ur', 'ٹارچ بند کرو', torch(false)], ['ur', 'بیٹری کتنی ہے', bat], ['ur', 'کتنے بجے ہیں', eq(TIME)],
  ['or', 'ସକାଳ ସାତଟାରେ ଆଲାର୍ମ ଲଗାଅ', A(7)], ['or', 'ଦଶ ମିନିଟର ଟାଇମର ଲଗାଅ', T(600)], ['or', 'ରମେଶଙ୍କୁ ଫୋନ କର', call('ରମେଶ')], ['or', 'କ୍ୟାମେରା ଖୋଲ', open('କ୍ୟାମେରା')], ['or', 'ଟର୍ଚ୍ଚ ବନ୍ଦ କର', torch(false)], ['or', 'ବ୍ୟାଟେରୀ କେତେ ଅଛି', bat], ['or', 'କେତେଟା ବାଜିଛି', eq(TIME)],
  ['te', 'ఉదయం ఏడు గంటలకు అలారం పెట్టు', A(7)], ['te', 'ఉదయం ఆరున్నర గంటలకు అలారం పెట్టు', A(6, 30)], ['te', 'పది నిమిషాల టైమర్ పెట్టు', T(600)], ['te', 'రెండు గంటల టైమర్ పెట్టు', T(7200)], ['te', 'రమేష్‌కు ఫోన్ చేయి', call('రమేష్')], ['te', 'రమేష్‌కి నేను వస్తున్నాను అని మెసేజ్ పంపు', sms('రమేష్', 'నేను వస్తున్నాను'), 'ask'], ['te', 'కెమెరా తెరువు', open('కెమెరా')], ['te', 'టార్చ్ ఆపు', torch(false)], ['te', 'బ్యాటరీ ఎంత ఉంది', bat], ['te', 'సమయం ఎంత', eq(TIME)],
  ['kn', 'ಬೆಳಿಗ್ಗೆ ಏಳು ಗಂಟೆಗೆ ಅಲಾರಂ ಇಡು', A(7)], ['kn', 'ಹತ್ತು ನಿಮಿಷದ ಟೈಮರ್ ಇಡು', T(600)], ['kn', 'ರಮೇಶ್‌ಗೆ ಫೋನ್ ಮಾಡು', call('ರಮೇಶ್')], ['kn', 'ಕ್ಯಾಮೆರಾ ತೆರೆ', open('ಕ್ಯಾಮೆರಾ')], ['kn', 'ಟಾರ್ಚ್ ಆಫ್ ಮಾಡು', torch(false)], ['kn', 'ಬ್ಯಾಟರಿ ಎಷ್ಟು ಇದೆ', bat], ['kn', 'ಈಗ ಸಮಯ ಎಷ್ಟು', eq(TIME)],
  ['ta', 'காலை ஏழரை மணிக்கு அலாரம் வை', A(7, 30)], ['ta', 'பத்து நிமிட டைமர் வை', T(600)], ['ta', 'ரமேஷுக்கு போன் செய்', call('ரமேஷ்')], ['ta', 'அம்மாவுக்கு போன் பண்ணு', call('அம்மா')], ['ta', 'ரமேஷுக்கு நான் வருகிறேன் என்று மெசேஜ் அனுப்பு', sms('ரமேஷ்', 'நான் வருகிறேன்'), 'ask'], ['ta', 'கேமரா திற', open('கேமரா')], ['ta', 'டார்ச் ஆஃப் செய்', torch(false)], ['ta', 'பேட்டரி எவ்வளவு இருக்கிறது', bat], ['ta', 'இப்போது மணி என்ன', eq(TIME)],
  ['ml', 'രാവിലെ ഏഴ് മണിക്ക് അലാറം വെക്കൂ', A(7)], ['ml', 'രാവിലെ ഏഴുമണിക്ക് അലാറം വെക്കൂ', A(7)], ['ml', 'പത്ത് മിനിറ്റ് ടൈമർ വെക്കൂ', T(600)], ['ml', 'രമേശിനെ വിളിക്കൂ', call('രമേശ്')], ['ml', 'ക്യാമറ തുറക്കൂ', open('ക്യാമറ')], ['ml', 'ടോർച്ച് ഓഫ് ചെയ്യൂ', torch(false)], ['ml', 'ബാറ്ററി എത്രയുണ്ട്', bat], ['ml', 'സമയം എത്രയായി', eq(TIME)],
];
// Things that must go to the AI, not be guessed.
const none = [
  'cancel my alarm', "don't call Ramesh", 'who called me yesterday', 'what is the battery life of iPhone 15', 'what time is it in London', 'how do I open a bank account',
  'how much is a phone', 'why is my phone hot', 'explain black holes in simple words', 'tell me about Call of Duty', 'set an alarm for 7 every monday', 'wake me up tomorrow at 5 pm',
  'open the door for me and tell a joke about cats please', 'what is a flashlight made of', 'write a message for my boss',
  'अलार्म बंद करो', 'मुंबई में मौसम कैसा है', 'भारत का प्रधानमंत्री कौन है', 'रमेश को फोन मत लगाओ', 'फोन कैसे ठीक करें', 'एक कहानी सुनाओ', 'चाय कैसे बनाते हैं',
  'अलार्म रद्द कर', 'मला एक गोष्ट सांग', 'पुण्यात पाऊस पडेल का', 'फोन किसने बनाया',
];
let bad = 0;
const fail = m => { bad++; console.log(m); };
for (const [lang, said, want, ask] of cases) {
  const r = C.parse(said, '', NOW), got = r && (r.answer || [r.name, r.args]), text = JSON.stringify(got);
  const ok = want instanceof RegExp ? r && want.test(r.answer) : JSON.stringify(want) === text;
  if (!ok) fail(`${lang}: ${said}\n   wanted ${want instanceof RegExp ? want : JSON.stringify(want)}\n   got    ${text}`);
  else if (r.sure !== !ask) fail(`${lang}: ${said}: sure=${r.sure}`);
  else if (C.parse(said, lang, NOW).lang.slice(0, 2) !== lang) fail(`${lang}: ${said}: understood as ${r.lang}`);
}
for (const said of none) {
  const r = C.parse(said, '', NOW);
  if (r && r.sure) fail(`should ask the AI: ${said}\n   got ${JSON.stringify(r.answer || [r.name, r.args])}`);
}
for (const id of Object.keys(window.MitraWords)) {
  const w = window.MitraWords[id];
  assert.equal(C.yesNo(w.yes.split('|')[0]), true, id + ' yes');
  assert.equal(C.yesNo(w.no.split('|')[0]), false, id + ' no');
}
assert.equal(C.yesNo('I know'), null);
console.log(`${cases.length + none.length} phrases, ${bad} wrong`);
process.exit(bad ? 1 : 0);
