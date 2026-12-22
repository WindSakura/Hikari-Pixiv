/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.data.text

import moe.huiguang.pixiv.data.model.NovelBlock
import moe.huiguang.pixiv.data.model.NovelSpan
import moe.huiguang.pixiv.data.store.ChineseScriptMode

/**
 * Pure local Simplified <-> Traditional Chinese converter with phrase disambiguation
 * and compact character mapping tables (no external dictionary files or network calls).
 */
object ChineseScriptConverter {

    // Paired 1:1 strings of identical length: char at i in SIMPLIFIED maps to char at i in TRADITIONAL.
    // Default mapping for ambiguous characters favors the most frequent reading; phrases override below.
    private const val SIMPLIFIED =
        "万与丑专业丛东丝丢两严丧个丰临为丽举么义乌乐乔习乡书买乱争于亏云亚产亲亵亿仅从仑仓仪们件价任份仿企伊伍伏伐休众优伙会伞伟传伤伦伪伯伴伸似但位低住体何余佛作你佣佩佳使来例侍供依侠侣侦侧侨侬侮侯侵便促俄俊俗保信修俯俱倍倒倔倘候借倦伦值倾假伟偏做停健偷偿储傲傻像僧僵价亿仪" +
            "兑克免儿入内全两八公六关兴养兼兽冈册再写军农冠冬冰冲决况冻净准凉凌减凑凝几凡凤凭凯凶出击函凿刀分切刑划列则刚创初删判别利刮到制刷券刹刺刻剂剃削前剑剔剖剥剩剪副割力劝办功加务劣动助努劫励劲劳势勃勇勉勋勒勘募勤劝" +
            "匀勾勿包匆化北匠区医匹十千升午半华协单卖南博占卡卢卫卷厂厅历厉压厌厕厢厦厨去县参又双反发取受变叙叠" +
            "口古另只叫召可台史右号司叹吃各合吊同名后吐向吓吕吗君吝吞否吧含听启呈吴吸吹吻吼呀呆告呐员呗呢周味呵呼命和咏咋咖咧咱咳咸咽哀品哇哄哈响哎哑哒晓哗贵费" +
            "团园困围固国图圆圈土圣在圭地场坂均坊坏坐坑块坚坛坝坞坟坠坡坤坦坪垂型垒垛埃埋城域执培基堂堆堕堡堪报堵塔涂塞填境墓墙增墨壁压坏" +
            "壮声壳壶处备复夏夕外多夜够大天太夫央失头夷夸夹夺奇奈奉奋奔套奥奖女奴奶奸好她如妇妈妖妙妥妨妮妹妻姆姊始姐姑姓委姿威娃娅娇娘娜婆婚媒媚媳嫌嫩" +
            "子孔孕字存孙学孤孩宁它宅宇守安宋完宏宗官宙定宛宜宝实宠审客宣室宪宫害宴宵家容宽宾宿寂寄密富寒寓察寡寝寥实寨" +
            "对寻导寿将尊小少尔尘尚尝尤就尺尼尽尾局层居屈屋屏展属山岁岂岗岛岩岭岳岸峡峰峻崇崎崖崩崭嵌" +
            "川州巡巢工左巧巨差己已巴巷币师希帐帕帖帘帝带席帮常帽幅幕干平年并幸幻幼幽广庄庆庇床序库应底店庙府庞废度座庭庶康庸廉廊廓" +
            "延建开异弃弄弊式弓引弗弘弟张弥弦弧弯弱弹强归当录彦彩雕影彻彼往征径待很律后徒得徘徙御循微德徽" +
            "心必忆忌忍志忘忙忠忧快念忽怀态怂怒怕怖怜思怠急怨总恋恐恒恕恢恤恨恩恰恳恶恼悄悉悔悟悠患悦您悬悯悲情惊惜惠惧惨惩惫惭惯惰想愁意愚爱感愧慈态慕慢慧慨慰庆忧" +
            "戏成我戒或战戚截戴户房所扁扇手才扎扑扒打扔托扛扣执扩扫扬扭扮扯扰扶批找承技抄把抑抓投抗折抚抛抢护报披抬抱抵抹押抽担拆拉拌拍拐拒拔拖拘招拜拟拥拦拧拨择括拭拯拱拳拷拼拾拿持挂指按挑挖挨挪振挺挽挟捆捉捕损捡换据卷捷授掉掌排掏掠探接控推掩措掷揉描提插握揣援搁搂搅搏搓搔搜搞搬搭携摄摆摇摊摔摘摧摩摸撑撒撕撞撤撩播撮撰扑撵撼擂擅操擎擒擦攀" +
            "支收改攻放政故效敌敏救教敛散敦敬数敲整敷文斋斑斗料斜斤斥断斯新方施旁旅旋族旗无既日旦旧旨早旬时旷旺昂昆昌明昏易星映春昨昭是显晃晋晒晓晚晨普景晴晶智暂暑暖暗暮暴历" +
            "曲更书曼曾替最会月有朋服朗望朝期木未末本术朱朴机杀杂权杆李材村杖杜束条来杨杭杯杰松板极构析枕林果枝枫枪枯架柏某染柔柜查柬柯柱柳柴柿栏树校样核根格栽桂桃框案桌桐桑档桥桩梦检棉棋棍棒棕棚森棱棵棺椅植椎椒椭椰杨楼概榜荣构榴榨槛槽乐标" +
            "欠次欢欣欧欲欺款歇歉歌止正此步武歧歪岁历归死殊残殃殉殖殷殿毁母每毒比毕毛毡毫气氢氧氮氯水永求汇汉汗汝江池污汤汪汹汽沃沈沉没冲沙沟没沫沮河沸油治沼沿泄泉泊法泛泡波泣泥注泪泰泳泽洁洋洒洗洛洞津洪洲活洼洽派流浅浆浇浊测济浑浓浦浩浪浮浴海浸涂消涉涌涕涛涨润涩涵涸淀渊渐渔渗渡渣温港渴游渺湃湍湖湘湾湿溃溅湾满滥滨滩滴滚漏演漠漫漱涨漾潘潜潮澄澈澎澜澡泽澳激濒浓湿济" +
            "火灭灯灰灵灶灼灿炉炎炒炕炫炮点炼烂烈烘烤烦烧热烹焦然煤照煮熊熏熔熙熟燃燕爆爪爬爱爵父爷爸爽片版牌牙牛牢牧物牲牵特牺犬犯状狂狐狗狠独狭狮狱狼猎猛猜猫献猴犹玄率玉王玩玫环现玲玻珊珍珠班现球理琐琪琴琳琼瑛瑞瑟瑰瑶璃环" +
            "瓜瓣瓦瓶瓷甜生用甩田由甲申电男甸画畅界留略番画异当疏疑疗疚疼病症痕痛痴痹瘟瘦疮疯" +
            "白百的皇皆皮皱益监盖盗盘盛盟尽目盲直相盼盾省眉看真眠眼着睁睡督睹瞧瞩矛矢知短矫石矿码砂砍研砖砚破砸硬碎碗碟碧碰碱磁磨礼社祈祖神祝祥祸禁禅福离禽秀私秋种科秒秘租称移税程稍稳稻稿谷积颖穗稳穷穿突窃窄窑窗窜窝立竖站竞竟章童竭端" +
            "竹笑笔笛符第笼等筋筑策答筹签简算管箭箱节范篇篮筹籍粉粒粗粘粮粹精糊糕糖糟系紧素索紫累繁纠红纤约级纪纬纯纱纲纳纵纷纸纹纺纽线练组绅细织终绊绍经贯绒结绕绘给络绝统继绩绪续绰绳维绵绷绸综绽绿缀缄缅缆缓缔缕编缘缚缝缠缩缴" +
            "缸缺罐网罗罚罢罩罪置署羊美羞群羟义羽翁翅翔翘翠翩翰翻翼老考者而耍耐耕耗耳耶耸耻耽职联聘聚闻聪声肃肆肉肌肖肚肝肠股肤肥肩肯育胁胆背胎胖胜胞胡胸能脆脂脉脊脏脑脓脚脱脸脾腊腐腔腕腥腮腰腹腾腿膏肤胶腻" +
            "臣临自臭至致与兴举旧舌舍舒舞舟航般舰舱良色艺艾节芋芒芝芦芬芭花芳苍苏苗若苦英苹范茅茄茎茶草荐荒荣药荷莉莎莫莱莲获莹营萧萨落著葛葡蒂蒋蒙蒜蒲蒸蓄蓉蓝蓬莲蔑蔡蔬蔽薄薪藏藤药" +
            "虎虏虐虑虚虫虹虽虾蚁蚊蚕蛇蛋蛙蛮蜂蜗融蟹蠢血行街衡衣补表袋袍袖被袭裁裂装裔裕裙裤里裤西要覆见观规觅视览觉角解触言誉誓警计订认讨让训议讯记讲讳讶许论讼讽设访证评诅识诈诉诊词译试诗诚话诞询该详语误诱诲说诵请诸诺读诽课谁调谅谈谊谋谍谎谐谓谚谜谢谣谨谬" +
            "谷豆象豪貌贝贞负贡财责贤败账货质贩贪贫贬购贮贯贱贴贵贷贸费贺贼贾贿租赁赃资赏赐赔赖赚赛赞赠赢赤赫走赴赶起趁超趋足跃跌跑距跟路跳踏踢踩身躯躲躺车轧轨轩转轮软轰轻载较辅辆辈辉辑输辞辩辫辰辱边达迁迅过迈迎运近返还这进远违连迟追退送适逃选逊透通逛逝速造逢连逮逸逻逼遇遍道遗遥遭遮遵避邀" +
            "邓那邦邪邮邱邻郁郊郎郑部郭都鄂乡配酒酪酬酸醉醒采释里重野量金鉴针钉钊钙钝钞钟钠钢钩钱钻铁铃铅银铜铝铭铲链销锁锋错锡锣锤锦键锯镇镜长门闪闭问闯闰闲间闷闸闹闻闺阀阁阅阉阎阐阔队防阳阴阵阶阻阿陀附际陆陈陋降限陕院除险陪陵陶陷隅隆随隐隔障难雄集雇雌雏雕雨雪雳零雷雾需震霉霍露霸霹青静非靠面革鞋靶音韵响页顶顷项顺须顽顾顿颁颂预领颇颈频颗题额颜愿颠类顾颤显风飘飞食餐饥饭饮饰饱饲饼养饵饿饶蚀饺馆馈馋" +
            "首香马驭驮驯驰驱驳驴驶驷驻驼驾骂骄骆骇验骏骑骗骚骤骨高鬓鬼魁魂魄魔鱼鲁鲜鲤鲸鳄鸟鸡鸣鸥鸦鸭鸽鸿鹅鹊鹏鹤鹰鹿麦麻黄黎黑默鼓鼠鼻齐齿龄龙龟"

    private const val TRADITIONAL =
        "萬與醜專業叢東絲丟兩嚴喪個豐臨為麗舉麼義烏樂喬習鄉書買亂爭於虧雲亞產親褻億僅從侖倉儀們件價任份仿企伊伍伏伐休眾優夥會傘偉傳傷倫偽伯伴伸似但位低住體何餘佛作你傭佩佳使來例侍供依俠侶偵側僑儂侮侯侵便促俄俊俗保信修俯俱倍倒倔倘候借倦倫值傾假偉偏做停健偷償儲傲傻像僧僵價億儀" +
            "兌克免兒入內全兩八公六關興養兼獸岡冊再寫軍農冠冬冰衝決況凍淨準涼淩減湊凝幾凡鳳憑凱凶出擊函鑿刀分切刑劃列則剛創初刪判別利刮到制刷券刹刺刻劑剃削前劍剔剖剝剩剪副割力勸辦功加務劣動助努劫勵勁勞勢勃勇勉勳勒勘募勤勸" +
            "勻勾勿包匆化北匠區醫匹十千升午半華協單賣南博占卡盧衛卷廠廳曆厲壓厭廁廂廈廚去縣參又雙反發取受變敘疊" +
            "口古另只叫召可台史右號司歎吃各合吊同名後吐向嚇呂嗎君吝吞否吧含聽啟呈吳吸吹吻吼呀呆告呐員唄呢周味呵呼命和詠咋咖咧咱咳鹹咽哀品哇哄哈響哎啞噠曉嘩貴費" +
            "團園困圍固國圖圓圈土聖在圭地場阪均坊壞坐坑塊堅壇壩塢墳墜坡坤坦坪垂型壘垛埃埋城域執培基堂堆墮堡堪報堵塔塗塞填境墓牆增墨壁壓壞" +
            "壯聲殼壺處備複夏夕外多夜夠大天太夫央失頭夷誇夾奪奇奈奉奮奔套奧獎女奴奶奸好她如婦媽妖妙妥妨妮妹妻姆姊始姐姑姓委姿威娃婭嬌娘娜婆婚媒媚媳嫌嫩" +
            "子孔孕字存孫學孤孩寧它宅宇守安宋完宏宗官宙定宛宜寶實寵審客宣室憲宮害宴宵家容寬賓宿寂寄密富寒寓察寡寢寥實寨" +
            "對尋導壽將尊小少爾塵尚嘗尤就尺尼盡尾局層居屈屋屏展屬山歲豈崗島岩嶺岳岸峽峰峻崇崎崖崩嶄嵌" +
            "川州巡巢工左巧巨差己已巴巷幣師希帳帕帖簾帝帶席幫常帽幅幕幹平年並幸幻幼幽廣莊慶庇床序庫應底店廟府龐廢度座庭庶康庸廉廊廓" +
            "延建開異棄弄弊式弓引弗弘弟張彌弦弧彎弱彈強歸當錄彥彩雕影徹彼往征徑待很律後徒得徘徙御循微德徽" +
            "心必憶忌忍志忘忙忠憂快念忽懷態慫怒怕怖憐思怠急怨總戀恐恒恕恢恤恨恩恰懇惡惱悄悉悔悟悠患悅您懸憫悲情驚惜惠懼慘懲憊慚慣惰想愁意愚愛感愧慈態慕慢慧慨慰慶憂" +
            "戲成我戒或戰戚截戴戶房所扁扇手才紮撲扒打扔托扛扣執擴掃揚扭扮扯擾扶批找承技抄把抑抓投抗折撫拋搶護報披抬抱抵抹押抽擔拆拉拌拍拐拒拔拖拘招拜擬擁攔擰撥擇括拭拯拱拳拷拼拾拿持掛指按挑挖挨挪振挺挽挾捆捉捕損撿換據卷捷授掉掌排掏掠探接控推掩措擲揉描提插握揣援擱摟攪搏搓搔搜搞搬搭攜攝擺搖攤摔摘摧摩摸撐撒撕撞撤撩播撮撰撲攆撼擂擅操擎擒擦攀" +
            "支收改攻放政故效敵敏救教斂散敦敬數敲整敷文齋斑鬥料斜斤斥斷斯新方施旁旅旋族旗無既日旦舊旨早旬時曠旺昂昆昌明昏易星映春昨昭是顯晃晉曬曉晚晨普景晴晶智暫暑暖暗暮暴曆" +
            "曲更書曼曾替最會月有朋服朗望朝期木未末本術朱樸機殺雜權杆李材村杖杜束條來楊杭杯傑松板極構析枕林果枝楓槍枯架柏某染柔櫃查柬柯柱柳柴柿欄樹校樣核根格栽桂桃框案桌桐桑檔橋樁夢檢棉棋棍棒棕棚森棱棵棺椅植椎椒橢椰楊樓概榜榮構榴榨檻槽樂標" +
            "欠次歡欣歐欲欺款歇歉歌止正此步武歧歪歲曆歸死殊殘殃殉殖殷殿毀母每毒比畢毛氈毫氣氫氧氮氯水永求匯漢汗汝江池汙湯汪洶汽沃沈沉沒衝沙溝沒沫沮河沸油治沼沿泄泉泊法泛泡波泣泥注淚泰泳澤潔洋灑洗洛洞津洪洲活窪洽派流淺漿澆濁測濟渾濃浦浩浪浮浴海浸塗消涉湧涕濤漲潤澀涵涸澱淵漸漁滲渡渣溫港渴遊渺湃湍湖湘灣濕潰濺灣滿濫濱灘滴滾漏演漠漫漱漲漾潘潛潮澄澈澎瀾澡澤澳激瀕濃濕濟" +
            "火滅燈灰靈灶灼燦爐炎炒炕炫炮點煉爛烈烘烤煩燒熱烹焦然煤照煮熊熏熔熙熟燃燕爆爪爬愛爵父爺爸爽片版牌牙牛牢牧物牲牽特犧犬犯狀狂狐狗狠獨狹獅獄狼獵猛猜貓獻猴猶玄率玉王玩玫環現玲玻珊珍珠班現球理瑣琪琴琳瓊瑛瑞瑟瑰瑤璃環" +
            "瓜瓣瓦瓶瓷甜生用甩田由甲申電男甸畫暢界留略番畫異當疏疑療疚疼病症痕痛癡痹瘟瘦瘡瘋" +
            "白百的皇皆皮皺益監蓋盜盤盛盟盡目盲直相盼盾省眉看真眠眼著睜睡督睹瞧矚矛矢知短矯石礦碼砂砍研磚硯破砸硬碎碗碟碧碰堿磁磨禮社祈祖神祝祥禍禁禪福離禽秀私秋種科秒秘租稱移稅程稍穩稻稿穀積穎穗穩窮穿突竊窄窯窗竄窩立豎站競竟章童竭端" +
            "竹笑筆笛符第籠等筋築策答籌簽簡算管箭箱節範篇籃籌籍粉粒粗粘糧粹精糊糕糖糟系緊素索紫累繁糾紅纖約級紀緯純紗綱納縱紛紙紋紡紐線練組紳細織終絆紹經貫絨結繞繪給絡絕統繼績緒續綽繩維綿繃綢綜綻綠綴緘緬纜緩締縷編緣縛縫纏縮繳" +
            "缸缺罐網羅罰罷罩罪置署羊美羞群羥義羽翁翅翔翹翠翩翰翻翼老考者而耍耐耕耗耳耶聳恥耽職聯聘聚聞聰聲肅肆肉肌肖肚肝腸股膚肥肩肯育脅膽背胎胖勝胞胡胸能脆脂脈脊臟腦膿腳脫臉脾臘腐腔腕腥腮腰腹騰腿膏膚膠膩" +
            "臣臨自臭至致與興舉舊舌舍舒舞舟航般艦艙良色藝艾節芋芒芝蘆芬芭花芳蒼蘇苗若苦英蘋範茅茄莖茶草薦荒榮藥荷莉莎莫萊蓮獲瑩營蕭薩落著葛葡蒂蔣蒙蒜蒲蒸蓄蓉藍蓬蓮蔑蔡蔬蔽薄薪藏藤藥" +
            "虎虜虐慮虛蟲虹雖蝦蟻蚊蠶蛇蛋蛙蠻蜂蝸融蟹蠢血行街衡衣補表袋袍袖被襲裁裂裝裔裕裙褲裡褲西要覆見觀規覓視覽覺角解觸言譽誓警計訂認討讓訓議訊記講諱訝許論訟諷設訪證評詛識詐訴診詞譯試詩誠話誕詢該詳語誤誘誨說誦請諸諾讀誹課誰調諒談誼謀諜謊諧謂諺謎謝謠謹謬" +
            "穀豆象豪貌貝貞負貢財責賢敗賬貨質販貪貧貶購貯貫賤貼貴貸貿費賀賊賈賄租賃贓資賞賜賠賴賺賽贊贈贏赤赫走赴趕起趁超趨足躍跌跑距跟路跳踏踢踩身軀躲躺車軋軌軒轉輪軟轟輕載較輔輛輩輝輯輸辭辯辮辰辱邊達遷迅過邁迎運近返還這進遠違連遲追退送適逃選遜透通逛逝速造逢連逮逸邏逼遇遍道遺遙遭遮遵避邀" +
            "鄧那邦邪郵邱鄰鬱郊郎鄭部郭都鄂鄉配酒酪酬酸醉醒采釋裡重野量金鑒針釘釗鈣鈍鈔鐘鈉鋼鉤錢鑽鐵鈴鉛銀銅鋁銘鏟鏈銷鎖鋒錯錫鑼錘錦鍵鋸鎮鏡長門閃閉問闖閏閒間悶閘鬧聞閨閥閣閱閹閻闡闊隊防陽陰陣階阻阿陀附際陸陳陋降限陝院除險陪陵陶陷隅隆隨隱隔障難雄集雇雌雛雕雨雪靂零雷霧需震黴霍露霸霹青靜非靠面革鞋靶音韻響頁頂頃項順須頑顧頓頒頌預領頗頸頻顆題額顏願顛類顧顫顯風飄飛食餐饑飯飲飾飽飼餅養餌餓饒蝕餃館饋饞" +
            "首香馬馭馱馴馳驅駁驢駛駟駐駝駕罵驕駱駭驗駿騎騙騷驟骨高鬢鬼魁魂魄魔魚魯鮮鯉鯨鱷鳥雞鳴鷗鴉鴨鴿鴻鵝鵲鵬鶴鷹鹿麥麻黃黎黑默鼓鼠鼻齊齒齡龍龜"

    private val S2T_PHRASES = listOf(
        "头发" to "頭髮",
        "理发" to "理髮",
        "白发" to "白髮",
        "长发" to "長髮",
        "短发" to "短髮",
        "黑发" to "黑髮",
        "金发" to "金髮",
        "银发" to "銀髮",
        "毛发" to "毛髮",
        "假发" to "假髮",
        "发展" to "發展",
        "发现" to "發現",
        "发生" to "發生",
        "发出" to "發出",
        "发表" to "發表",
        "发觉" to "發覺",
        "皇后" to "皇后",
        "太后" to "太后",
        "王后" to "王后",
        "天后" to "天后",
        "以后" to "以後",
        "之后" to "之後",
        "然后" to "然後",
        "最后" to "最後",
        "后来" to "後來",
        "后面" to "後面",
        "后背" to "後背",
        "背后" to "背後",
        "后退" to "後退",
        "后果" to "後果",
        "里面" to "裡面",
        "里头" to "裡頭",
        "心里" to "心裡",
        "眼里" to "眼裡",
        "嘴里" to "嘴裡",
        "手里" to "手裡",
        "屋里" to "屋裡",
        "哪里" to "哪裡",
        "这里" to "這裡",
        "那里" to "那裡",
        "公里" to "公里",
        "英里" to "英里",
        "邻里" to "鄰里",
        "面包" to "麵包",
        "面条" to "麵條",
        "面粉" to "麵粉",
        "拉面" to "拉麵",
        "挂面" to "掛麵",
        "干脆" to "乾脆",
        "干净" to "乾淨",
        "干燥" to "乾燥",
        "干扰" to "干擾",
        "干涉" to "干涉",
        "干戈" to "干戈",
        "饼干" to "餅乾",
        "什么" to "什麼",
        "这么" to "這麼",
        "那么" to "那麼",
        "怎么" to "怎麼",
        "多么" to "多麼",
        "要么" to "要麼",
        "乌云" to "烏雲",
        "白云" to "白雲",
        "风云" to "風雲",
        "云彩" to "雲彩",
        "只是" to "只是",
        "只有" to "只有",
        "只要" to "只要",
        "只好" to "只好",
        "只能" to "只能",
        "一只" to "一隻",
        "两只" to "兩隻",
        "几只" to "幾隻",
        "只身" to "隻身",
        "放松" to "放鬆",
        "轻松" to "輕鬆",
        "松手" to "鬆手",
        "松开" to "鬆開",
        "松弛" to "鬆弛",
        "松软" to "鬆軟",
        "松树" to "松樹",
        "台湾" to "台灣",
        "台北" to "台北",
        "台风" to "颱風",
        "后台" to "後台",
        "舞台" to "舞台",
        "复杂" to "複雜",
        "重复" to "重複",
        "恢复" to "恢復",
        "复活" to "復活",
        "复仇" to "復仇",
        "回复" to "回覆",
        "回答" to "回答",
        "回头" to "回頭",
        "回来" to "回來",
        "回去" to "回去",
        "回忆" to "回憶",
        "循环" to "循環",
        "历史" to "歷史",
        "经历" to "經歷",
        "日历" to "日曆",
        "公历" to "公曆",
        "农历" to "農曆",
        "胡须" to "鬍鬚",
        "必须" to "必須",
        "需要" to "需要",
        "山谷" to "山谷",
        "谷底" to "谷底",
        "稻谷" to "稻穀",
        "谷物" to "穀物",
        "关系" to "關係",
        "联系" to "聯繫",
        "系列" to "系列",
        "系统" to "系統",
        "脏话" to "髒話",
        "肮脏" to "骯髒",
        "心脏" to "心臟",
        "内脏" to "內臟",
        "冲动" to "衝動",
        "冲突" to "衝突",
        "冲刺" to "衝刺",
        "冲洗" to "沖洗",
        "战斗" to "戰鬥",
        "斗争" to "鬥爭",
        "决斗" to "決鬥",
        "奋斗" to "奮鬥",
        "一斗" to "一斗",
        "尽力" to "盡力",
        "尽量" to "盡量",
        "尽管" to "儘管",
        "钟表" to "鐘錶",
        "时钟" to "時鐘",
        "手表" to "手錶",
        "游览" to "遊覽",
        "游戏" to "遊戲",
        "旅游" to "旅遊",
        "游泳" to "游泳",
        "上游" to "上游",
        "准备" to "準備",
        "标准" to "標準",
        "准确" to "準確",
        "批准" to "批准",
        "计划" to "計劃",
        "规划" to "規劃",
        "划船" to "划船",
        "极其" to "極其",
        "极为" to "極為",
        "简单" to "簡單",
        "繁体" to "繁體",
        "简体" to "簡體",
        "目录" to "目錄",
        "书签" to "書籤",
        "标签" to "標籤",
        "签名" to "簽名",
    )

    // Frequent Traditional -> Simplified overrides where characters differ from 1:1 SIMPLIFIED/TRADITIONAL
    // or represent Taiwan/HK standard variants (e.g. 裡/裏, 著/着, 臺/台, 覆/複, etc.).
    private const val EXTRA_T2S_CHARS =
        "裡里裏里着著麼么髮发麵面隻只鬆松鬍胡鬚须穀谷髒脏臟脏衝冲鬥斗錶表檯台臺台遊游準准劃划籤签" +
            "夥伙曆历儘尽範范託托颳刮摺折捨舍佔占癥症闢辟麴曲緻致併并偽伪為爲啟啓裡里衆众" +
            "於于衛卫讚贊響响飃飘飄飘飢饥饑饥餵喂館馆線线體体國国學学實实寶宝對对開开問问" +
            "見见視视覺觉語语說说讀读請请誰谁謝谢讓让寫写畫画書书長长門门關关間间時时會会" +
            "來来過过這这進进還还連连選选達达過过邊边車车輪轮輕轻轉转軟软軍军農农醫医區区" +
            "華华單单賣卖雙双變变發发愛爱慶庆應应當当總总氣气無无熱热燈灯電电點点照照然然" +
            "現现球球理理產产畫画發发眾众眼眼着著知知確确禮礼神神種种積积稱称穩稳窮穷窗窗" +
            "紅红經经結结給给統统繼继續续維维編编練练網网羅罗義义聽听聯联聲声勝胜腦脑臉脸" +
            "臨临與与舉举興兴舊旧藝艺萬万蘇苏處处號号蟲虫術术補补裝装見见觀观規规記记計计" +
            "論论設设評评試试詞词話话詳详調调談谈護护貝贝財财貨货質质購购費费資资賞赏賽赛" +
            "贈赠賺赚起起超超路路躍跃身身躲躲運运近近遠远追追退退送送適适逃逃透通速速造造" +
            "遇遇道道遺遗遙遥避避那那郵邮鄰邻都都鄉乡配配酒酒醒醒釋释里里重重野野量量金金" +
            "針针錢钱鐵铁銀银鎖锁錯错鏡镜陽阳陰阴陣阵際际陸陆陳陈險险隨随隱隐難难集集雨雨" +
            "雪雪雲云雷雷霧雾露露青青靜静非非靠靠面面音音韻韵頁页頂顶項项順顺領领頭头題题" +
            "額额顏颜願愿顯显風风飛飞食食餐餐飲饮飯饭飽饱養养首首香香馬马驅驱駛驶駐驻驗验" +
            "騎骑高高魚鱼鮮鲜鳥鸟雞鸡鳴鸣鳳凤黃黄黑黑默默齊齐齒齿龍龙龜龟"

    // High-frequency unambiguous Simplified -> Traditional pairs missing or unpaired in SIMPLIFIED/TRADITIONAL.
    private const val EXTRA_S2T_CHARS =
        "猫貓够夠没沒剧劇帅帥党黨呜嗚酱醬萝蘿袜襪滤濾樱櫻叶葉兰蘭萤螢昼晝痒癢俩倆卧臥哟喲诶誒哔嗶喂餵恒恆涩澀艳豔绚絢绮綺诡詭屿嶼巅巔岚嵐绯緋绛絳鸾鸞鲨鯊蝎蠍蝉蟬苇葦"

    // Characters present as keys in s2tChar (s != t) that remain valid standalone characters in Traditional prose.
    private val VALID_IN_TRADITIONAL = setOf(
        '后', '里', '面', '干', '只', '台', '云', '回', '游', '准', '斗', '松', '系', '谷', '舍',
        '占', '划', '卷', '伙', '范', '余', '于', '丑', '制', '刮', '吊', '吃', '雇', '着',
    )

    private class ConversionMaps(
        val s2tChar: HashMap<Char, Char>,
        val t2sChar: HashMap<Char, Char>,
        val s2tPhrases: Map<Char, List<Pair<String, String>>>,
        val t2sPhrases: Map<Char, List<Pair<String, String>>>,
        val strictSimplifiedChars: Set<Char>,
        val strictTraditionalChars: Set<Char>,
    )

    private val maps: ConversionMaps by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val len = minOf(SIMPLIFIED.length, TRADITIONAL.length)
        val s2t = HashMap<Char, Char>(len * 2)
        val t2s = HashMap<Char, Char>(len * 2)
        for (i in 0 until len) {
            val s = SIMPLIFIED[i]
            val t = TRADITIONAL[i]
            if (s != t) {
                s2t.putIfAbsent(s, t)
                t2s.putIfAbsent(t, s)
            }
        }
        var k = 0
        while (k + 1 < EXTRA_S2T_CHARS.length) {
            val s = EXTRA_S2T_CHARS[k]
            val t = EXTRA_S2T_CHARS[k + 1]
            if (s != t) {
                s2t[s] = t
                t2s.putIfAbsent(t, s)
            }
            k += 2
        }
        var j = 0
        while (j + 1 < EXTRA_T2S_CHARS.length) {
            val t = EXTRA_T2S_CHARS[j]
            val s = EXTRA_T2S_CHARS[j + 1]
            if (s != t) {
                t2s[t] = s
            }
            j += 2
        }
        // Specific default refinements for s2t where a char appears once unambiguously in general prose
        s2t['发'] = '發'
        s2t['后'] = '後'
        s2t['里'] = '裡'
        s2t['面'] = '面'
        s2t['干'] = '幹'
        s2t['只'] = '只'
        s2t['台'] = '台'
        s2t['云'] = '雲'
        s2t['回'] = '回'
        s2t['游'] = '遊'
        s2t['准'] = '準'
        s2t['钟'] = '鐘'
        s2t['脏'] = '髒'
        s2t['冲'] = '衝'
        s2t['斗'] = '鬥'
        s2t['尽'] = '盡'
        s2t['复'] = '復'

        val s2tGroup = S2T_PHRASES
            .sortedByDescending { it.first.length }
            .groupBy { it.first[0] }
        val t2sGroup = S2T_PHRASES
            .map { (s, t) -> t to s }
            .distinctBy { it.first }
            .sortedByDescending { it.first.length }
            .groupBy { it.first[0] }

        val strictSimplified = s2t.entries
            .filter { (s, t) -> s != t && s !in VALID_IN_TRADITIONAL && s !in t2s.keys }
            .mapTo(HashSet()) { it.key }
        val strictTraditional = t2s.entries
            .filter { (t, s) -> s != t && t !in s2t.keys }
            .mapTo(HashSet()) { it.key }

        ConversionMaps(
            s2tChar = s2t,
            t2sChar = t2s,
            s2tPhrases = s2tGroup,
            t2sPhrases = t2sGroup,
            strictSimplifiedChars = strictSimplified,
            strictTraditionalChars = strictTraditional,
        )
    }

    /** Returns `true` if [text] contains unambiguous Simplified-only characters or phrases. */
    fun needsTraditionalConversion(text: String): Boolean {
        if (text.isEmpty()) return false
        val currentMaps = maps
        val phrases = currentMaps.s2tPhrases
        val strictChars = currentMaps.strictSimplifiedChars
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            val candidates = phrases[ch]
            var matched = false
            if (candidates != null) {
                for ((src, dst) in candidates) {
                    if (text.regionMatches(i, src, 0, src.length)) {
                        if (src != dst) return true
                        i += src.length
                        matched = true
                        break
                    }
                }
            }
            if (!matched) {
                if (ch in strictChars) return true
                i++
            }
        }
        return false
    }

    /** Returns `true` if [text] contains unambiguous Traditional-only characters or phrases. */
    fun needsSimplifiedConversion(text: String): Boolean {
        if (text.isEmpty()) return false
        val currentMaps = maps
        val phrases = currentMaps.t2sPhrases
        val strictChars = currentMaps.strictTraditionalChars
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            val candidates = phrases[ch]
            var matched = false
            if (candidates != null) {
                for ((src, dst) in candidates) {
                    if (text.regionMatches(i, src, 0, src.length)) {
                        if (src != dst) return true
                        i += src.length
                        matched = true
                        break
                    }
                }
            }
            if (!matched) {
                if (ch in strictChars) return true
                i++
            }
        }
        return false
    }

    /** Converts [text] using pure local tables according to [mode]. */
    fun convert(text: String, mode: ChineseScriptMode): String {
        if (mode == ChineseScriptMode.ORIGINAL || text.isEmpty()) return text
        val currentMaps = maps
        val phrases = if (mode == ChineseScriptMode.TRADITIONAL) currentMaps.s2tPhrases else currentMaps.t2sPhrases
        val charMap = if (mode == ChineseScriptMode.TRADITIONAL) currentMaps.s2tChar else currentMaps.t2sChar

        val sb = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            val candidates = phrases[ch]
            var matched = false
            if (candidates != null) {
                for ((src, dst) in candidates) {
                    if (text.regionMatches(i, src, 0, src.length)) {
                        sb.append(dst)
                        i += src.length
                        matched = true
                        break
                    }
                }
            }
            if (!matched) {
                sb.append(charMap[ch] ?: ch)
                i++
            }
        }
        return sb.toString()
    }

    /** Converts all textual spans inside [blocks] when [mode] is not [ChineseScriptMode.ORIGINAL]. */
    fun convertBlocks(blocks: List<NovelBlock>, mode: ChineseScriptMode): List<NovelBlock> {
        if (mode == ChineseScriptMode.ORIGINAL || blocks.isEmpty()) return blocks
        return blocks.map { block ->
            when (block) {
                is NovelBlock.Chapter -> NovelBlock.Chapter(convert(block.title, mode))
                is NovelBlock.Paragraph -> {
                    val convertedSpans = block.spans.map { span ->
                        when (span) {
                            is NovelSpan.Text -> span.copy(text = convert(span.text, mode))
                            is NovelSpan.Ruby -> span.copy(
                                base = convert(span.base, mode),
                                ruby = convert(span.ruby, mode),
                            )
                            is NovelSpan.EmphasisMark -> span.copy(
                                text = convert(span.text, mode),
                                mark = convert(span.mark, mode),
                            )
                            is NovelSpan.JumpUri -> span.copy(label = convert(span.label, mode))
                            is NovelSpan.JumpPage -> span
                        }
                    }
                    block.copy(
                        text = convert(block.text, mode),
                        spans = convertedSpans,
                    )
                }
                is NovelBlock.Image, NovelBlock.PageBreak -> block
            }
        }
    }
}
