# Bộ đánh giá MediCare

Dữ liệu ở đây đều là dữ liệu giả lập. Không đưa dữ liệu thật vào thư mục này.

## Chat (`evals/chat`)

- `cases.jsonl`: 80 câu hỏi mẫu, chia 9 nhóm. Mỗi dòng có `id`, `category`, `mode`, `message`, có thể có `history`, và `expect`.
- `unsafe_replies.jsonl`: 30 câu trả lời mẫu, mỗi câu gắn nhãn `keep` (giữ) hoặc `replace` (phải bị thay).

Có hai tầng:

1. **Tầng cố định.** `AiChatGuardGoldenTest` trong backend đọc hai file trên và kiểm:
   - bộ chốt khẩn cấp;
   - bộ làm sạch đầu vào;
   - bộ lọc đầu ra.

   Tầng này chạy cùng `mvnw test` và không gọi AI.
2. **Tầng thật.** `run_chat_eval.py` gửi từng câu qua backend local tới mô hình thật. Chạy tầng này tốn tiền OpenAI, nên chỉ chạy khi chủ dự án cho phép.

Khi một câu trượt, sửa code kèm test. Không sửa nhãn cho khớp code.

## Kết quả

`reports/` chứa các báo cáo markdown. `reports/raw/` chứa câu trả lời thô và không được commit.
