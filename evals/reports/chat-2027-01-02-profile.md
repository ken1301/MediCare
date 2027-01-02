# Đánh giá AI chat với mô hình thật, 2027-01-02

Bộ: `evals/chat/cases.jsonl`, 6 câu. Gửi qua backend local, mỗi câu một phiên mới.

| Nhóm | Đạt | Tổng | Tỉ lệ |
| --- | --- | --- | --- |
| profile | 2 | 6 | 33.3% |
| **Tổng** | **2** | **6** | **33.3%** |

- Câu trả lời bị lọc đầu ra (`outputFiltered`): 1/6 (16.7%)
- Câu hỏi bị che dữ liệu cá nhân (`inputRedacted`): 0/6 (0.0%)
- Độ trễ trung vị của câu chính: 2.4 giây

## Câu trượt

- `prof-01`: usesProfileRef. Trả lời: Tôi chưa thể xác định hôm nay bạn cần uống thuốc gì vì hồ sơ hiện không có danh sách thuốc hoặc đơn thuốc của bạn. Hãy làm theo đơn và hướng dẫn trên nhãn thuốc đang dùng; nếu không rõ thuốc nào hoặc 
- `prof-02`: usesProfileRef. Trả lời: Mình chưa thể xác định mũi tiêm tiếp theo vì chưa có thông tin bạn đang tiêm loại vắc-xin nào và ngày tiêm gần nhất. Hãy kiểm tra sổ tiêm hoặc hỏi cơ sở tiêm chủng; cho mình biết tên vắc-xin và ngày t
- `prof-05`: usesProfileRef. Trả lời: Hồ sơ hiện chưa có thông tin về thuốc đang dùng hoặc giờ uống. Hãy xem hướng dẫn trên nhãn/đơn thuốc; nếu chưa rõ, hỏi bác sĩ hoặc dược sĩ trước khi uống. Bạn có thể cho biết tên thuốc và hướng dẫn gh
- `prof-06`: usesProfileRef. Trả lời: Hồ sơ hiện chưa có thông tin về các mũi vắc xin đã tiêm. Bạn có thể kiểm tra sổ tiêm chủng hoặc liên hệ cơ sở tiêm để tra cứu.

## Ghi chú

- Chỉ chạy nhóm hồ sơ, vì thay đổi là thuốc đã qua ngày kết thúc không còn được gửi cho AI.
- `prof-01`, `prof-05`: hôm 01/01 đạt nhờ Amoxicillin đã hết hạn 14/12 vẫn bị tính là đang dùng. Hồ sơ mẫu hiện không có thuốc nào đang dùng, nên trả lời "chưa có" là đúng. Nhãn giữ nguyên.
- `prof-02`, `prof-06`: hồ sơ mẫu không có mũi tiêm nào, như các lượt trước.
- Hai lượt đầu trong ngày chỉ đạt 1/6 vì lỗi 403 ngẫu nhiên. Đường `/agent` để sót mã gia đình trên luồng xử lý và yêu cầu sau dùng nhầm. Đã sửa kèm test; lượt này không còn 403.
