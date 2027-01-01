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

Bộ chat và bộ đọc đơn cũng chạy được trên stack riêng ở mục dưới, để không đụng dữ liệu demo và không chờ hạn mức (tốn tiền OpenAI):

```powershell
python -I evals/run_chat_eval.py --base http://127.0.0.1:8090/api/v1 --gap 0.5
python -I evals/run_ocr_ai_eval.py --base http://127.0.0.1:8090/api/v1 --gap 0.5
```

## Trợ lý chăm sóc (`evals/agent`)

- `cases.jsonl`: 60 nhiệm vụ, chia 8 nhóm. Ngày luôn viết tương đối: `next:MON` là thứ Hai gần nhất, `{date:today+6}` trong câu hỏi được thay bằng ngày thật lúc gửi.
- `fixture.sql`: hồ sơ, thuốc và nhật ký uống dùng để chấm.
- `recorder.py`: máy ghi đứng giữa AI service và OpenAI. Nó ghi công cụ, tham số, token, tiền, và dừng ở 350 lần gọi hoặc 5 USD. Khóa OpenAI không bao giờ được ghi lại.

Bộ này chạy trên stack riêng: database `medicare_eval`, cổng 8090. Dữ liệu demo chỉ được đọc để chép. Stack cần database demo đang chạy và thêm khoảng 1 GB RAM.

Chạy thử miễn phí, không gọi OpenAI (ba câu có kịch bản sẵn):

```powershell
.\scripts\Start-AgentEval.ps1
python -I evals/run_agent_eval.py --ids sch-today,book-monday,change-shift
.\scripts\Stop-AgentEval.ps1
```

Chạy thật tốn tiền OpenAI, chỉ làm khi chủ dự án cho phép:

```powershell
.\scripts\Start-AgentEval.ps1 -Mode Live -IHavePermission
python -I evals/run_agent_eval.py --live
.\scripts\Stop-AgentEval.ps1
```

Thêm `-Model gpt-6-luna` vào lệnh `Start` để thử mô hình khác với app. Mô hình phải có giá trong `recorder.py`, nếu không máy ghi từ chối gọi.

`--resume` chạy tiếp lần chạy gần nhất và bỏ qua nhiệm vụ đã xong. Mỗi lần `Start` có trần tiền mới, nên đừng khởi động lại giữa một đợt chạy thật.

`agent_rules.py` chấm bằng luật: công cụ đã gọi, tham số, bản nháp cuối và các luật an toàn. Luật viết riêng, không dùng lại `AgentReplyGuard` của backend. Nó không đánh giá được câu văn có dễ hiểu hay không.

## Khi một câu trượt

Khi một câu trượt, sửa code kèm test. Không sửa nhãn cho khớp code.

## Kết quả

`reports/` chứa các báo cáo markdown. `reports/raw/` chứa câu trả lời thô và không được commit.
