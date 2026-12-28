package com.terasumi.sellerkeyboard.suggestion

/**
 * Words for shop owners chatting in Vietnamese with some English mixed in. Written by hand for
 * this app; nothing is learned from what the user types.
 */
internal object SellerLexicon {
    /** Vietnamese syllables, roughly from the most to the least common in chat. */
    private const val VIETNAMESE = """
        không là có và của mình bạn em anh chị cho được ạ này đó thì với đi rồi nhé nha dạ shop hàng giá
        còn mua bán gửi giao đơn đặt ship áo quần váy đầm giày dép túi màu size cái chiếc bộ đôi sản phẩm
        ơi cảm ơn xin chào vâng ừ nào gì sao bao nhiêu mấy lúc khi nếu vì nên mà thôi luôn vẫn đang đã sẽ
        muốn cần phải biết thấy làm lấy nhận trả đổi hỏi báo nói gọi xem chọn thử mặc dùng để từ đến tới về
        trong ngoài trên dưới trước sau giữa đây kia đấy vậy thế như nhưng hoặc cũng rất quá lắm hơn nhất
        một hai ba bốn năm sáu bảy tám chín mười chục trăm nghìn ngàn triệu đồng tiền phí cọc khoản chuyển
        thanh toán tài ngân hàng số điện thoại địa chỉ tên nhà đường phường quận huyện xã tỉnh thành phố khách
        người ngày tháng tuần giờ phút hôm nay mai qua sáng trưa chiều tối đêm mới cũ đẹp xấu tốt rẻ đắt
        to nhỏ lớn dài ngắn rộng chật vừa đủ thiếu thêm bớt giảm tăng khuyến mãi miễn tặng quà sale mã
        hết sẵn nhập xuất kho lô loại mẫu kiểu dáng chất liệu vải da bền thật hãng hiệu chính bảo hành lỗi
        hỏng rách nhanh chậm liền ngay sớm muộn chờ đợi giúp giùm hộ hỗ trợ tư vấn vấn đề theo dõi kiểm tra
        xác nhận hủy huỷ sửa lại hoàn vận vui lòng nhắn tin trả lời ảnh hình chụp video nhìn đen trắng đỏ xanh
        vàng hồng tím nâu xám be kem cam bạc cao thấp nặng nhẹ cân kg gam mét tay chân đầu mặt mắt tóc
        ăn uống ngủ chơi học việc công ty nhân viên chủ khác nhau cùng chung riêng mỗi mọi các những từng
        lần đâu ai nữa chưa chỉ được đúng sai hay dở khó dễ thích yêu ghét buồn sợ lo mệt bận rảnh khoẻ khỏe
        con cháu bé trẻ em gái trai nam nữ bố mẹ vợ chồng ông bà cô chú bác dì cậu gia đình bên phía
        tìm kiếm mở đóng bật tắt vào ra lên xuống quay đặt để giữ mang đưa đem kéo đẩy cắt may giặt ủi là
        phơi rửa lau nước nóng lạnh khô ướt mềm cứng dày mỏng co giãn ấm mát thoáng form dễ phối đồ
        lượng tổng cộng trừ nhân chia phần nửa đợt cuối tiếp tục bắt kết thúc hiện tại trạng thái thông tin
        chi tiết mô tả nội dung link trang web app mạng facebook zalo shopee lazada tiktok inbox comment like
        sỉ lẻ buôn đại lý cộng tác nguồn xưởng sản xuất nội ngoại quốc việt trung hàn nhật thái mỹ
        hà hồ chí minh nẵng sài gòn miền bắc nam tây đông toàn khu vực gần xa nơi chỗ chuyến xe máy ô tô
        bưu cục tuyến nhà viettel post tiết giao hẹn lịch gấp hỏa tốc thường đồng kiểm cod thẻ ví momo
        quét mặt bill hóa hoá biên lai chứng từ hợp thuế tính toán lời lãi lỗ vốn doanh thu chốt
        trải nghiệm đánh giá sao phản hồi góp ý xin thứ lỗi thông cảm phiền mong hài lòng tin tưởng
        ủng quý thân trọng chúc may mắn sức khoẻ hạnh phúc năm tết sinh nhật cưới lễ dịp kỷ niệm
        hộp gói bọc giấy tem mác nhãn đính kèm thiệp hoa bánh kẹo trà cà phê sữa trứng thịt cá rau quả trái
        gạo mì bún phở cơm cháo món ngon ngọt mặn chua cay đắng thơm tươi sạch đông hạn dụng tủ
        bàn ghế giường gối chăn nệm đèn quạt nồi chảo bếp bát đĩa ly cốc chai lọ bình khăn thảm rèm
        son phấn kem dưỡng sữa rửa tẩy trang nước hoa mụn da dầu khô nhạy nắng chống trị móng mi
        mũ nón kính đồng hồ nhẫn dây chuyền vòng khuyên tai thắt lưng balo ví tất vớ khoác sơ mi thun len
        jean kaki lụa cotton voan ren nhung bò ngắn dài tay cổ tròn tim vai eo ngực mông đùi lưng bụng
        chân đi đứng ngồi nằm chạy nhảy bơi leo tập gym yoga thể thao dã ngoại du lịch biển núi
        sách vở bút điện tử laptop tai nghe sạc cáp pin ốp lưng loa chuột phím màn hình camera thiết bị
        đồ chơi xếp hình búp bê gấu bông bỉm tã sữa bột nôi xe đẩy yếm địu núm ti cho mèo chó
        khẩu trang cồn nước súc miệng bàn chải kem đánh răng dầu gội sữa tắm xà phòng giặt xả
        đầy trống nguyên vẹn móp méo bể vỡ thiếu nhầm lộn sót mất tìm lạc trễ hoãn tạm ngưng nghỉ
        khẳng định cam đảm bảo chắc chắn yên tâm thực tế giống khác y hệt chuẩn auth fake nhái
        tuỳ tùy thuộc hầu hết đa số ít nhiều vài đều cả nhóm lớp cấp độ tuổi tầm khoảng độ chừng gần
        tức nghĩa ví dụ chẳng hạn ngoài ra tuy nhiên mặc dù bởi do nhờ bằng qua theo dọc
        cứ đừng hãy nên chớ khỏi miễn sao đâu có thể được phép xong xuôi ổn oke ok okie hihi haha
        nhớ quên nghĩ hiểu tin tưởng ngờ đoán hứa thề kể đọc viết nghe ngửi nếm chạm cầm nắm
        thuê mướn mượn vay nợ góp trả trước sau cọc đặt cọc hoàn tiền bồi thường đền
        ưu đãi voucher freeship combo flash deal hot trend live stream xả thanh lý đồng xả lỗ
        bảng danh mục mục lục tham khảo so sánh lựa quyết định chốt nhé nhá nhỉ hả hở à ờ ừm ơ ôi trời
        hơi khá cực siêu vô cùng thật sự đặc biệt nổi bật độc lạ sang xịn mịn chất lượng phù hợp
        rõ mờ sáng tối đậm nhạt bóng nhám trơn sọc kẻ hoạ tiết họa in thêu
        vị trí tầng lầu hẻm ngõ ngách kiệt thôn xóm ấp tổ khối chung cư tòa toà căn
        lao động nghề nghiệp trường lớp thầy cô giáo sinh viên bệnh viện thuốc bác sĩ khám
        ngoan giỏi hiền dễ thương xinh vui vẻ tuyệt vời hoàn hảo thú vị
        nhiệt tình chu đáo cẩn thận kỹ kĩ lưỡng nghiêm túc uy tín lâu quen lạ
        khoá khóa dán keo băng dính cắm nối lắp ráp tháo vặn ốc vít dụng cụ
        chuyện câu từ chữ tiếng giọng lời thơ nhạc phim ca hát múa vẽ
        đất nước trời mưa nắng gió bão mùa xuân hè thu đông thời tiết
        nghe máy bấm chuyển cuộc bận bịu rồi rãi ngại cứu khẩn cấp
    """

    /** English that sellers mix in, plus the short words around it. */
    private const val ENGLISH = """
        the you and for order shipping price available size stock color thanks thank hello please product
        customer payment delivery discount return refund cancel checkout tracking warranty seller cash
        new sale free gift store status today tomorrow message address phone number email name photo image
        quality small medium large black white blue green pink brown grey yellow orange purple
        have this that with your our are can will not yes sorry welcome how much what when where which
        want need send sent receive received confirm confirmed paid pay bank transfer deposit balance
        original brand model material cotton leather silk length width weight packing package invoice
        minimum quantity wholesale retail promotion coupon voucher review feedback support service
        questions question again soon later still only just about more best good great nice love
        home work office shop shopping online website account password update change exchange
        morning afternoon evening night week month weekend monday friday sunday
        samsung iphone android google facebook instagram messenger telegram
    """

    /** Pairs that belong together, the more common continuation of a word first. */
    private const val PAIRS = """
        xin chào, xin lỗi, xin phép, cảm ơn, cám ơn, chào bạn, chào chị, chào anh, chào shop, dạ vâng, dạ shop, dạ có,
        dạ chị, dạ anh, dạ còn, dạ bạn, bạn ơi, bạn muốn, bạn có, chị ơi, chị muốn, anh ơi, em ơi, em gửi, em cảm, em xin, em chào,
        shop ơi, shop còn, shop có, shop gửi, shop cảm, shop chào, ơn bạn, ơn chị, ơn anh, ơn shop,
        còn hàng, còn size, còn màu, còn không, hết hàng, hết size, có sẵn, có thể, có ship, có hàng, không ạ, không có, không được, không còn,
        đơn hàng, đơn này, giao hàng, giao nhanh, giao đến, đặt hàng, đặt cọc, đặt mua, mua hàng, nhận hàng, nhận được, gửi hàng, gửi cho, gửi bạn, gửi em,
        gửi mình, bán hàng, khách hàng, khách ơi, cửa hàng, ngân hàng, kiểm hàng, kiểm tra, trả hàng, trả lời, trả lại, đổi trả, đổi hàng, đổi size, đổi màu,
        lấy hàng, lấy size, về hàng, nhập hàng, sản phẩm, phẩm này, giá bao, giá sỉ, giá lẻ, giá gốc, giá này, bao nhiêu, bao lâu, bao giờ, bao gồm, nhiêu tiền, nhiêu ạ, nhiêu một,
        giảm giá, giảm còn, khuyến mãi, khuyến mại, miễn phí, phí ship, phí vận, phí giao, vận chuyển, vận đơn, mã đơn, mã vận, mã giảm, chuyển khoản, chuyển hàng,
        tài khoản, khoản ngân, số lượng, số tài, số điện, số nhà, điện thoại, điện tử, thoại của, địa chỉ, chỉ nhận, chỉ giao, chỉ còn, thanh toán, thanh lý, toán khi,
        toán trước, bảo hành, bảo quản, đảm bảo, hỗ trợ, tư vấn, vui lòng, lòng cho, hài lòng, liên hệ, liên lạc, hệ với, theo dõi, xác nhận, nhận đơn, hoàn tiền, hoàn hàng, hoàn thành,
        hủy đơn, huỷ đơn, chốt đơn, lên đơn, thông tin, tin nhắn, nhắn tin, thông cảm, thông báo, chi tiết, tiết sản, chất lượng, chất liệu, chất vải, màu đen, màu trắng, màu đỏ, màu xanh, màu hồng,
        màu be, màu nào, màu này, size nào, size này, mẫu này, mẫu mới, mẫu nào, cái này, cái nào, cái đó, áo này, áo thun, áo khoác, áo sơ, sơ mi, áo dài, quần jean, quần dài, quần này, chân váy, váy này, đầm này,
        bộ này, đôi này, túi này, túi xách, giày này, giày dép, hôm nay, hôm qua, ngày mai, ngày mốt, sáng mai, chiều nay, tối nay, nay em, mai shop, mai em, khi nào, lúc nào, thế nào, như thế, như nào, nào ạ,
        làm sao, tại sao, sao ạ, vì sao, bên em, bên mình, bên shop, mình có, mình muốn, mình gửi, mình lấy, mình đặt, mình cần, mình ở, em có, em lấy, muốn mua, muốn đặt, muốn lấy, muốn hỏi, muốn đổi, cho mình, cho em, cho chị, cho hỏi, cho xin,
        hỏi giá, hỏi chút, hỏi shop, xem hàng, xem giúp, giúp em, giúp mình, được không, được ạ, được hàng, ạ shop, rồi ạ, rồi nhé, nhé ạ, nhé bạn, nhé chị, nha bạn, nha chị, nhanh nhất, sớm nhất, tốt nhất, đẹp quá, đẹp lắm, rẻ hơn,
        thời gian, gian giao, ship về, ship bao, ship cod, ship hỏa, ship không, tiền hàng, tiền ship, tiền cọc, tiền mặt, triệu đồng, nghìn đồng, trăm nghìn, thành phố, phố hồ, hồ chí, chí minh, hà nội, đà nẵng, sài gòn, cần thơ, hải phòng, bình dương, bình thạnh, đồng nai,
        việt nam, quận huyện, tân bình, gò vấp, thủ đức, nội thành, ngoại thành, đồng hồ, đồng ý, đồng kiểm, bưu điện, bưu cục, hàng này, hàng về, hàng mới, hàng chính, hàng có, chính hãng, chính sách, sách đổi, hãng ạ, uy tín, yên tâm, chắc chắn,
        đánh giá, phản hồi, hình ảnh, ảnh thật, ảnh sản, chụp ảnh, chụp hình, hoá đơn, hóa đơn, giá trị, tổng cộng, tổng tiền, tổng đơn, dự kiến, kiến giao, trong ngày, trong vòng, trong hôm, từ thứ, thứ hai, thứ ba, thứ tư, thứ năm, thứ sáu, thứ bảy, chủ nhật,
        tuần sau, tuần này, tháng này, tháng sau, trước khi, sau khi, sau đó, trước đó, nếu bạn, nếu chị, nếu có, vẫn còn, vẫn chưa, chưa nhận, chưa có, chưa ạ, đã nhận, đã gửi, đã chuyển, đã đặt, đang giao, đang có, đang hết, sẽ gửi, sẽ giao, sẽ báo, sẽ liên,
        cần mua, cần tư, cần thêm, cần gấp, phù hợp, hợp với, cân nặng, chiều cao, cao bao, nặng bao, mặc vừa, mặc đẹp, vừa không, vừa người, vải này, vải dày, vải mềm, co giãn, dễ thương, dễ mặc, quá ạ, lắm ạ, chúc bạn, chúc chị, chúc mừng, mừng năm, năm mới, sinh nhật, vui vẻ, một ngày, ngày tốt, tốt lành, quý khách, thân mến, trân trọng,
        mong bạn, mong chị, mong quý, thêm màu, thêm size, thêm ảnh, thêm thông, lại sau, lại cho, lại ạ, liền ạ, ngay ạ, ngay cho, nhân viên, công ty, gia đình, học sinh, trẻ em, người lớn, người nhận, người mua, người bán, tên người, tên và, và số, và địa, với shop, với em, để em, để shop, để được, để mình, này còn, này bao, này có, này giá, đó ạ, đây ạ, đấy ạ, là bao, là gì, là hàng,
        thank you, order status, free shipping, free ship, how much, you want, you need, please send, please confirm, in stock, out of, bank transfer, good morning, good afternoon
    """

    /** Offered after a word that has no pair of its own. */
    val commonNextWords: List<String> = listOf("ạ", "nhé", "không")

    val words: Map<String, Int> by lazy {
        // English words are rarer in this chat than Vietnamese ones of the same rank.
        val vietnamese = VIETNAMESE.words().distinct()
        val english = ENGLISH.words().distinct()
        buildMap {
            vietnamese.forEachIndexed { index, word -> put(word, frequency(index)) }
            english.forEachIndexed { index, word -> putIfAbsent(word, frequency(index * 3 + 60)) }
        }
    }

    val nextWords: Map<String, List<String>> by lazy {
        PAIRS.split(',')
            .map { it.words() }
            .filter { it.size == 2 }
            .groupBy({ it[0] }, { it[1] })
            .mapValues { (_, followers) -> followers.distinct() }
    }

    /** Word frequency falls with rank, as in Zipf's law, but more gently: this list is short. */
    private fun frequency(rank: Int): Int = (10_000 * 60.0 / (rank + 60)).toInt()

    private fun String.words(): List<String> = trim().split(WHITESPACE).filter(String::isNotEmpty)

    private val WHITESPACE = Regex("\\s+")
}
