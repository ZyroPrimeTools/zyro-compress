# Next update notes (user device feedback, 2026-12-29 04:12 PKT)

User said: sirf note karlo, next update mein fix karna hai. Abhi wo mazeed
check kar raha hai ke kahin aur issue to nahi, wait karo taake sab issues
ek hi next update mein fix hon. BUILD ABHI START NAHI KARNA.

Screenshots:
- workspace/user/files/114213_45_njs4.jpg (General, save location)
- workspace/user/files/114212_46_nlpx.jpg (Home tools, footer marked X)
- workspace/user/files/114209_47_kpi1.jpg (Files, subtitle marked)

Issues note kiye:
1. Save location / path change karne par screen black blink karti hai.
   Wajah dhoondh kar fix karna hai, tap par full screen flicker na ho.
2. Home ke neeche "Free. Private. No watermark. On-device." wali line
   faltu hai, user ne X mark kiya hai, remove karni hai.
3. Files screen par "0 finished jobs · newest first" upar header mein
   bakwas lag raha hai. Usay neeche premium tareeqay se le kar aana hai,
   upar ka design kharab nahi karna. Agar upar rakhna bhi hai to sahi
   premium tareeqay se rakho.
4. Muse ne khud note kiya: Home tiles par ab bhi Roman Urdu dikh raha
   hai screenshot mein ("Bari videos dhoondo", "Kai videos ek sath"),
   halanke user ne kaha tha kahin Roman Urdu nazar na aaye. Next update
   mein ye bhi English karna hai aur asal scan dobara verify karna hai.
5. Files screenshot mein filter chips right se kate hue bhi dikhe
   (T wala chip). Verify karna hai ke v1.1.1 wrap ke baad bhi ye hai
   ya purana screenshot tha, aur ho to fix karna hai.
6. (2026-12-29 04:15 PKT) Filename builder ke andar aur bahar selection
   chips par click karne se bhi upar wali tarah blink/flicker hota hai,
   jaise save location par hota tha. Screenshots:
   workspace/user/files/114215_48_iadq.jpg,
   workspace/user/files/114217_49_8fz3.jpg. Har chip/selection tap par
   screen blink na kare, sirf wahi hissa smooth update ho. User ne phir
   kaha wait karo, build start nahi karna.
7. (2026-12-29 04:16 PKT) Settings row ko thora hold karne par bohat bara
   ripple circle poori card par phail jata hai (screenshot
   workspace/user/files/114221_50_vpzk.jpg, normal halat
   114219_51_cssf.jpg). Ripple sirf usi row ke andar clipped aur premium
   size ka hona chahiye, poori screen/card par nahi phailna chahiye.
   Yehi check har tappable row, tile aur chip par karna hai.
   User ki wazahat (04:18 PKT): card par hold/click ka effect premium
   tareeqay se nazar zaroor aaye, bas bara circle na bane. Effect sirf
   usi card/row ki poori shakal ke andar premium apps jaisa ho, jaisa
   premium apps mein hota hai.
8. (2026-12-29 04:20 PKT) Back karne par double haptic hota hai, yani
   double sound/vibration deta hai. Poora haptic system Meta aur bare
   brands jaisa premium hona chahiye, faltu aur sasta nahi. Har action
   par ek hi saaf halki premium haptic, back par double bilkul nahi,
   aur jahan zaroorat na ho wahan haptic na ho.
9. (2026-12-29 04:23 PKT) Animation achay se add karo. User ke mutabiq
   jitne maslay hain wo animation se hain. App aisi honi chahiye jaise
   Apple, Meta, Microsoft, Google aur Samsung ne mil kar banayi ho.
   Animation app ka bohat bara hissa hai, faltu nahi hona chahiye.
   Screenshots Appearance dark/light:
   workspace/user/files/114227_52_gbz0.jpg,
   workspace/user/files/114225_53_cx99.jpg.
   Matlab: har screen transition, chip selection, toggle, theme change,
   tab change, back, card press, sab smooth premium animation ke sath,
   blink/flicker bilkul nahi, aur animation faltu lambi ya sasti bhi
   nahi. Appearance screen par ab bhi bohat khaali jagah hai aur light
   theme mein logo dhula hua lag raha hai, ye bhi note hai.
10. (2026-12-29 04:25 PKT) About screen (screenshot
    workspace/user/files/1798500250826_54_lxhn.jpeg): Share app aur
    Reset settings walay card ka size thora kam/chota karo, aur wahan
    ek aur card Privacy Policy ke liye add karo. Privacy Policy ke
    andar data se related sab kuch proper professional tareeqay se ho,
    jaise woh 5 brands (Apple, Meta, Microsoft, Google, Samsung) karte
    hain. About screen ki khaali jagah bhi is se kaam ki ho jayegi.
11. (2026-12-29 04:28 PKT) Platform Pass card dono screens (Home aur
    Compress) par WhatsApp 16 MB ke sath ek jaisa hai, user ko ye nahi
    lagta ke dono mein ek hi ho. Card mein Social ke saaray platforms
    ke chotay icons add karo, user jis platform par chahe usi icon par
    click karke seedha usi ke liye aage jaye. Yahan sirf social
    platforms ke icons hon, proper premium 5 brands walay standard par.
    Screenshots: workspace/user/files/114233_55_hhxb.jpg,
    workspace/user/files/114236_56_5orh.jpg.
    Muse ne khud note kiya: Quick Compress tile par ab bhi Roman Urdu
    "Ek tap, smart size" dikh raha hai, English hona chahiye.

## Status (2026-12-29)
User said start the work and fix everything, including anything he
missed. All 11 notes plus self-found audit fixes shipped in
v1.2.0 (versionCode 5). Detail in BUILD_NOTES.md v1.2.0 section.
Device verdict pending.
