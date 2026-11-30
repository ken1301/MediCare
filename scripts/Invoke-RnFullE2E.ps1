param(
    [string]$BaseUrl = 'http://127.0.0.1:8080/api/v1',
    [Parameter(Mandatory = $true)][string]$TestPassword
)

$ErrorActionPreference = 'Stop'
$script:Tokens = @{}
$script:RefreshTokens = @{}
$script:Results = [System.Collections.Generic.List[object]]::new()
$script:State = @{}
# This suite mutates seeded synthetic accounts. Run once against a fresh local QA database;
# repeated runs can hit the auth rate limit and duplicate invitation/profile fixtures.

function Invoke-MediCareApi {
    param([string]$Actor, [string]$Method, [string]$Path, $Body = $null)
    $headers = @{}
    if ($Actor -and $script:Tokens.ContainsKey($Actor)) {
        $headers.Authorization = "Bearer $($script:Tokens[$Actor])"
    }
    $request = @{
        Uri = "$BaseUrl$Path"
        Method = $Method
        Headers = $headers
        SkipHttpErrorCheck = $true
        TimeoutSec = 25
    }
    if ($null -ne $Body) {
        $request.ContentType = 'application/json'
        $request.Body = $Body | ConvertTo-Json -Depth 30 -Compress
    }
    $response = Invoke-WebRequest @request
    $json = $null
    if ($response.Content) {
        try { $json = $response.Content | ConvertFrom-Json -Depth 40 } catch {}
    }
    return [pscustomobject]@{
        Status = [int]$response.StatusCode
        Json = $json
        Data = if ($json) { $json.data } else { $null }
    }
}

function Add-Check {
    param([string]$Name, [bool]$Pass, [string]$Detail = '')
    $script:Results.Add([pscustomobject]@{ Name = $Name; Pass = $Pass; Detail = $Detail })
}

function Check-Status {
    param([string]$Name, $Response, [int[]]$Expected = @(200, 201))
    $pass = $Expected -contains $Response.Status
    Add-Check $Name $pass "HTTP $($Response.Status); expected $($Expected -join '/')"
    return $pass
}

function Check-Value {
    param([string]$Name, [bool]$Pass, [string]$Detail = '')
    Add-Check $Name $Pass $Detail
    return $Pass
}

function Login-TestActor {
    param([string]$Name, [string]$Email)
    $response = Invoke-MediCareApi '' 'POST' '/auth/login' @{ email = $Email; password = $TestPassword }
    if (Check-Status "auth.login.$Name" $response @(200)) {
        $script:Tokens[$Name] = [string]$response.Data.accessToken
        $script:RefreshTokens[$Name] = [string]$response.Data.refreshToken
        $script:State[$Name + 'UserId'] = [long]$response.Data.user.id
        $script:State[$Name + 'Role'] = [string]$response.Data.user.role
    }
}

try {
    $suiteStartVietnam = [DateTimeOffset]::UtcNow.ToOffset([TimeSpan]::FromHours(7))
    if ($suiteStartVietnam.Hour -eq 23 -and $suiteStartVietnam.Minute -ge 30) {
        throw 'Run the one-shot E2E suite before 23:30 Vietnam time so medication check-in has a future slot today.'
    }
    $response = Invoke-MediCareApi '' 'GET' '/auth/me'
    Check-Status 'auth.anonymous-denied' $response @(401, 403) | Out-Null

    Login-TestActor 'patient' 'patient@rn-local.example.test'
    Login-TestActor 'family' 'family@rn-local.example.test'
    Login-TestActor 'doctor' 'doctor@rn-local.example.test'
    Login-TestActor 'pediatric' 'pediatric@rn-local.example.test'
    Login-TestActor 'moderator' 'moderator@rn-local.example.test'
    Login-TestActor 'admin' 'admin@rn-local.example.test'
    Check-Value 'auth.seed-role-map' (
        $script:State.patientRole -eq 'USER' -and $script:State.doctorRole -eq 'DOCTOR' -and
        $script:State.adminRole -eq 'ADMIN' -and $script:State.moderatorRole -eq 'USER'
    ) | Out-Null

    $response = Invoke-MediCareApi 'patient' 'GET' '/auth/me'
    Check-Status 'auth.me.patient' $response @(200) | Out-Null
    Check-Value 'auth.me.role-is-user' ($response.Data.role -eq 'USER') | Out-Null
    Check-Status 'role.doctor-inbox-allowed' (Invoke-MediCareApi 'doctor' 'GET' '/bookings/doctor') @(200) | Out-Null
    Check-Status 'role.patient-doctor-inbox-denied' (Invoke-MediCareApi 'patient' 'GET' '/bookings/doctor') @(403) | Out-Null
    Check-Status 'role.admin-doctor-inbox-denied' (Invoke-MediCareApi 'admin' 'GET' '/bookings/doctor') @(403) | Out-Null
    Check-Status 'role.admin-dashboard-allowed' (Invoke-MediCareApi 'admin' 'GET' '/admin/dashboard-stats') @(200) | Out-Null
    Check-Status 'role.doctor-admin-dashboard-denied' (Invoke-MediCareApi 'doctor' 'GET' '/admin/dashboard-stats') @(403) | Out-Null
    Check-Status 'role.patient-admin-reports-denied' (Invoke-MediCareApi 'patient' 'GET' '/admin/reports/v2?status=PENDING&page=0&size=20') @(403) | Out-Null

    $response = Invoke-MediCareApi 'patient' 'GET' '/families/my-list/v2?page=0&size=30'
    Check-Status 'family.patient-list' $response @(200) | Out-Null
    $family = $response.Data.content | Where-Object name -eq 'Gia dinh A' | Select-Object -First 1
    Check-Value 'family.seed-family-found' ($null -ne $family) | Out-Null
    $response = Invoke-MediCareApi 'patient' 'GET' '/health-profiles/me'
    Check-Status 'profile.patient-read-own' $response @(200) | Out-Null
    $patientProfileId = [long]$response.Data.id

    $response = Invoke-MediCareApi 'patient' 'POST' "/families/$($family.id)/invitations" @{ email = 'family@rn-local.example.test' }
    Check-Status 'family.invite-member' $response @(200, 201) | Out-Null
    $response = Invoke-MediCareApi 'family' 'GET' '/invitations/received'
    Check-Status 'family.invitation-inbox' $response @(200) | Out-Null
    $invitation = $response.Data | Where-Object { $_.familyId -eq $family.id -and $_.status -eq 'PENDING' } | Select-Object -First 1
    if ($invitation) {
        Check-Status 'family.accept-invitation' (Invoke-MediCareApi 'family' 'PUT' "/invitations/$($invitation.inviteId)" @{ status = 'ACCEPTED' }) @(200) | Out-Null
    } else {
        Add-Check 'family.accept-invitation' $false 'Pending invitation was not returned to invited account.'
    }

    $response = Invoke-MediCareApi 'patient' 'POST' '/profiles/dependents' @{
        familyId = $family.id; fullName = 'E2E Synthetic Child'; dateOfBirth = '2021-05-14';
        gender = 'FEMALE'; relationship = 'Con'
    }
    Check-Status 'profile.create-dependent' $response @(201) | Out-Null
    $dependentId = [long]$response.Data.id
    $script:State.dependentProfileId = $dependentId
    Check-Status 'profile.family-member-read' (Invoke-MediCareApi 'family' 'GET' "/health-profiles/$dependentId") @(200) | Out-Null
    Check-Status 'profile.nonmember-denied' (Invoke-MediCareApi 'moderator' 'GET' "/health-profiles/$dependentId") @(400, 403) | Out-Null
    Check-Status 'profile.update-medical-info' (Invoke-MediCareApi 'patient' 'PUT' "/health-profiles/$dependentId/medical-info" @{
        bloodType = 'O_POSITIVE'; allergies = 'Synthetic E2E only'; chronicDiseases = '';
        emergencyContactName = 'Synthetic Guardian'; emergencyContactPhone = '0900000000'; notes = 'Synthetic E2E only'
    }) @(200) | Out-Null
    $response = Invoke-MediCareApi 'patient' 'GET' "/families/$($family.id)/health-profiles/v2?page=0&size=50"
    Check-Status 'profile.family-list-readback' $response @(200) | Out-Null
    Check-Value 'profile.dependent-in-family-list' (@($response.Data.content | Where-Object id -eq $dependentId).Count -eq 1) | Out-Null

    # MedicationService generates today's logs only for future slots in Asia/Ho_Chi_Minh.
    # A fixed morning slot makes this check fail whenever the suite runs later in the day.
    $vietnamNow = [DateTimeOffset]::UtcNow.ToOffset([TimeSpan]::FromHours(7))
    $today = $vietnamNow.ToString('yyyy-MM-dd')
    $futureSlot = $vietnamNow.AddMinutes(10)
    if ($futureSlot.Date -ne $vietnamNow.Date) {
        throw 'Medication E2E needs a future slot today; run this one-shot suite before 23:50 Vietnam time.'
    }
    $response = Invoke-MediCareApi 'patient' 'POST' "/health-profiles/$dependentId/medications" @{
        medicineName = 'E2E synthetic vitamin'; dosage = '1 vien'; doseQuantity = 1; doseUnit = 'TABLET';
        frequency = 'ONCE_DAILY'; timesPerDay = 1; timeSlots = @($futureSlot.ToString('HH:mm')); startDate = $today;
        endDate = $vietnamNow.AddDays(7).ToString('yyyy-MM-dd'); notes = 'Synthetic E2E only'
    }
    Check-Status 'medication.create' $response @(201) | Out-Null
    $medicationId = [long]$response.Data.id
    $response = Invoke-MediCareApi 'patient' 'GET' "/health-profiles/$dependentId/medications?page=0&size=30"
    Check-Status 'medication.list-readback' $response @(200) | Out-Null
    Check-Value 'medication.created-record-visible' (@($response.Data.content | Where-Object id -eq $medicationId).Count -eq 1) | Out-Null
    $response = Invoke-MediCareApi 'patient' 'GET' "/medications/today?profileId=$dependentId"
    Check-Status 'medication.today-logs' $response @(200) | Out-Null
    $log = $response.Data | Where-Object medicationId -eq $medicationId | Select-Object -First 1
    if ($log) {
        Check-Status 'medication.check-in' (Invoke-MediCareApi 'patient' 'POST' "/medication-logs/$($log.id)/check-in" @{ status = 'TAKEN'; notes = 'Synthetic E2E check-in' }) @(200) | Out-Null
    } else { Add-Check 'medication.check-in' $false 'No generated medication log for today.' }

    $response = Invoke-MediCareApi 'patient' 'POST' "/health-profiles/$dependentId/growth-records" @{
        recordDate = $today; weightKg = 16.4; heightCm = 101.2; headCircumferenceCm = 49.0; notes = 'Synthetic E2E growth'
    }
    Check-Status 'growth.create' $response @(201) | Out-Null
    $growthId = [long]$response.Data.id
    $response = Invoke-MediCareApi 'patient' 'GET' "/health-profiles/$dependentId/growth-records?page=0&size=30"
    Check-Status 'growth.readback' $response @(200) | Out-Null
    Check-Value 'growth.created-record-visible' (@($response.Data.content | Where-Object id -eq $growthId).Count -eq 1) | Out-Null
    Check-Status 'growth.chart' (Invoke-MediCareApi 'patient' 'GET' "/health-profiles/$dependentId/growth-chart/v2") @(200) | Out-Null

    $scheduledDate = (Get-Date).AddDays(20).ToString('yyyy-MM-dd')
    $response = Invoke-MediCareApi 'patient' 'POST' "/health-profiles/$dependentId/vaccinations" @{
        vaccineName = 'E2E synthetic vaccine'; doseNumber = 1; status = 'PENDING'; date = $scheduledDate;
        location = 'Synthetic clinic'; doseIntervalDays = 30; notes = 'Synthetic E2E only'
    }
    Check-Status 'vaccination.create' $response @(201) | Out-Null
    $vaccineRecordId = [long]$response.Data.id
    $dose = $response.Data.doses | Where-Object doseNumber -eq 1 | Select-Object -First 1
    $doseId = [long]$dose.id
    $response = Invoke-MediCareApi 'patient' 'GET' "/health-profiles/$dependentId/vaccinations/v2?page=0&size=50"
    Check-Status 'vaccination.readback' $response @(200) | Out-Null
    $record = $response.Data.content | Where-Object id -eq $vaccineRecordId | Select-Object -First 1
    Check-Value 'vaccination.created-dose-visible' ($doseId -gt 0 -and @($record.doses | Where-Object id -eq $doseId).Count -eq 1) | Out-Null
    $rescheduledDate = $vietnamNow.AddDays(22).ToString('yyyy-MM-dd')
    $rescheduled = Invoke-MediCareApi 'patient' 'PUT' "/vaccination-doses/$doseId" @{
        scheduledDate = $rescheduledDate; location = 'Synthetic clinic B'; notes = 'Synthetic E2E updated'
    }
    Check-Status 'vaccination.reschedule' $rescheduled @(200) | Out-Null
    $updatedDose = $rescheduled.Data.doses | Where-Object id -eq $doseId | Select-Object -First 1
    Check-Value 'vaccination.rescheduled-dose-verified' ($updatedDose.scheduledDate -eq $rescheduledDate) | Out-Null

    $future = [DateTimeOffset]::UtcNow.AddDays(4).ToString("yyyy-MM-dd'T'HH:mm:ss'Z'")
    $response = Invoke-MediCareApi 'patient' 'POST' '/appointments' @{
        healthProfileId = $dependentId; doctorName = 'Synthetic doctor'; hospitalName = 'Synthetic clinic';
        address = 'Local demo only'; appointmentDate = $future; notes = 'Synthetic E2E appointment'
    }
    Check-Status 'appointment.create' $response @(201) | Out-Null
    $appointmentId = [long]$response.Data.id
    $response = Invoke-MediCareApi 'patient' 'GET' "/health-profiles/$dependentId/appointments/v2?page=0&size=50"
    Check-Status 'appointment.list-readback' $response @(200) | Out-Null
    Check-Value 'appointment.created-record-visible' (@($response.Data.content | Where-Object id -eq $appointmentId).Count -eq 1) | Out-Null
    Check-Status 'appointment.write-result-note' (Invoke-MediCareApi 'patient' 'PUT' "/appointments/$appointmentId/notes" @{ resultNotes = 'Synthetic E2E result' }) @(200) | Out-Null
    Check-Status 'appointment.complete' (Invoke-MediCareApi 'patient' 'PUT' "/appointments/$appointmentId/complete") @(200) | Out-Null
    Check-Status 'appointment.final-readback' (Invoke-MediCareApi 'patient' 'GET' "/health-profiles/$dependentId/appointments") @(200) | Out-Null

    $response = Invoke-MediCareApi 'patient' 'GET' '/notifications?page=0&size=20'
    Check-Status 'notifications.first-page' $response @(200) | Out-Null
    Check-Value 'notifications.page-bounded' (@($response.Data.content).Count -le 20) | Out-Null
    $notification = $response.Data.content | Select-Object -First 1
    if ($notification) { Check-Status 'notifications.mark-read' (Invoke-MediCareApi 'patient' 'PATCH' "/notifications/$($notification.id)/read") @(200) | Out-Null }
    Check-Status 'notifications.unread-count' (Invoke-MediCareApi 'patient' 'GET' '/notifications/unread-count') @(200) | Out-Null

    $response = Invoke-MediCareApi 'patient' 'GET' '/communities/1/posts?page=0&size=30'
    Check-Status 'community.posts-read' $response @(200) | Out-Null
    $approved = $response.Data.content | Where-Object status -eq 'APPROVED' | Select-Object -First 1
    if ($approved) { Check-Status 'community.comment-create' (Invoke-MediCareApi 'patient' 'POST' "/communities/posts/$($approved.id)/comments" @{ content = 'Synthetic E2E comment' }) @(201) | Out-Null; Start-Sleep -Seconds 6 }
    $response = Invoke-MediCareApi 'patient' 'POST' '/communities/1/posts' @{
        title = 'E2E synthetic moderation post'; content = 'Synthetic E2E only; no medical advice.'; tags = 'e2e,synthetic'
    }
    Check-Status 'community.post-submit' $response @(201) | Out-Null
    $postId = [long]$response.Data.id
    $script:State.communityPostId = $postId
    Add-Check 'community.post-starts-pending' ($response.Data.status -in @('PENDING_APPROVAL', 'PENDING')) "status=$($response.Data.status)"
    Check-Status 'community.member-cannot-see-pending-queue' (Invoke-MediCareApi 'patient' 'GET' '/communities/1/posts/pending?page=0&size=30') @(400, 403) | Out-Null
    Check-Status 'community.host-pending-queue' (Invoke-MediCareApi 'moderator' 'GET' '/communities/1/posts/pending?page=0&size=30') @(200) | Out-Null
    Check-Status 'community.member-cannot-approve' (Invoke-MediCareApi 'patient' 'POST' "/communities/posts/$postId/approve") @(400, 403) | Out-Null
    Check-Status 'community.host-approves' (Invoke-MediCareApi 'moderator' 'POST' "/communities/posts/$postId/approve") @(200) | Out-Null
    $response = Invoke-MediCareApi 'patient' 'GET' '/communities/1/posts?page=0&size=50'
    Check-Value 'community.approved-post-visible' (@($response.Data.content | Where-Object id -eq $postId).Count -eq 1) | Out-Null
    Check-Status 'community.report-post' (Invoke-MediCareApi 'patient' 'POST' "/posts/$postId/report" @{ reason = 'Synthetic E2E moderation report' }) @(201) | Out-Null
    $response = Invoke-MediCareApi 'patient' 'POST' '/communities/1/messages' @{ content = 'Synthetic E2E group message' }
    Check-Status 'groupchat.send' $response @(201) | Out-Null
    $messageId = [long]$response.Data._id
    $response = Invoke-MediCareApi 'patient' 'GET' '/communities/1/messages?page=0&size=30'
    Check-Status 'groupchat.readback' $response @(200) | Out-Null
    Check-Value 'groupchat.message-visible' (@($response.Data.content | Where-Object _id -eq $messageId).Count -eq 1) | Out-Null
    Check-Status 'groupchat.report-message' (Invoke-MediCareApi 'patient' 'POST' "/communities/messages/$messageId/report" @{ reason = 'Synthetic E2E message report' }) @(200, 201) | Out-Null
    $response = Invoke-MediCareApi 'admin' 'GET' '/admin/reports/v2?status=PENDING&page=0&size=50'
    Check-Status 'admin.moderation-queue' $response @(200) | Out-Null
    $script:State.pendingReports = @($response.Data.content | Where-Object { $_.postId -eq $postId -or $_.messageId -eq $messageId } | ForEach-Object id)
    Add-Check 'admin.sees-patient-reports' ($script:State.pendingReports.Count -ge 1)
    Check-Status 'admin.freeze-group' (Invoke-MediCareApi 'admin' 'POST' '/admin/groups/1/freeze?reason=Synthetic%20E2E%20test') @(200) | Out-Null
    $response = Invoke-MediCareApi 'patient' 'GET' '/communities/1/preview'
    Check-Status 'community.frozen-state-readback' $response @(200) | Out-Null
    Add-Check 'community.group-frozen' ([bool]$response.Data.frozen -or [bool]$response.Data.isFrozen)
    Check-Status 'community.frozen-group-blocks-post' (Invoke-MediCareApi 'patient' 'POST' '/communities/1/posts' @{ title = 'E2E blocked'; content = 'Should be blocked while group is frozen.' }) @(400,403) | Out-Null
    Check-Status 'admin.unfreeze-group' (Invoke-MediCareApi 'admin' 'POST' '/admin/groups/1/unfreeze?reason=Synthetic%20E2E%20cleanup') @(200) | Out-Null

    $response = Invoke-MediCareApi 'patient' 'GET' '/bookings/doctors'
    Check-Status 'booking.available-doctors' $response @(200) | Out-Null
    $doctorId = [long]$script:State.doctorUserId
    Add-Check 'booking.seed-doctor-listed' (@($response.Data | Where-Object id -eq $doctorId).Count -gt 0)
    $response = Invoke-MediCareApi 'patient' 'POST' '/bookings' @{
        doctorId = $doctorId; healthProfileId = $dependentId; requestType = 'ONLINE_CHAT';
        note = 'Synthetic E2E booking request'; preferredTimeNote = 'Any available local demo slot'
    }
    Check-Status 'booking.patient-create-online' $response @(201) | Out-Null
    $bookingId = [long]$response.Data.id
    $script:State.bookingId = $bookingId
    $response = Invoke-MediCareApi 'doctor' 'GET' '/bookings/doctor/v2?page=0&size=50'
    Check-Status 'booking.doctor-inbox-readback' $response @(200) | Out-Null
    Add-Check 'booking.assigned-doctor-sees-request' (@($response.Data.content | Where-Object id -eq $bookingId).Count -eq 1)
    Check-Status 'booking.patient-cannot-approve' (Invoke-MediCareApi 'patient' 'POST' "/bookings/$bookingId/approve") @(403) | Out-Null
    Check-Status 'booking.doctor-approve' (Invoke-MediCareApi 'doctor' 'POST' "/bookings/$bookingId/approve") @(200) | Out-Null
    $response = Invoke-MediCareApi 'doctor' 'POST' "/bookings/$bookingId/consultation-thread"
    Check-Status 'booking.provision-thread' $response @(200) | Out-Null
    $threadId = [long]$response.Data.id
    $script:State.threadId = $threadId
    Check-Status 'consultation.patient-reads' (Invoke-MediCareApi 'patient' 'GET' "/consultations/threads/$threadId/messages/v2?page=0&size=50") @(200) | Out-Null
    Check-Status 'consultation.nonparticipant-denied' (Invoke-MediCareApi 'moderator' 'GET' "/consultations/threads/$threadId/messages/v2?page=0&size=50") @(400, 403) | Out-Null
    $response = Invoke-MediCareApi 'patient' 'GET' '/bookings/patient/v2?page=0&size=50'
    Check-Status 'booking.patient-history' $response @(200) | Out-Null
    Add-Check 'booking.approved-readback' (@($response.Data.content | Where-Object { $_.id -eq $bookingId -and $_.status -eq 'APPROVED' }).Count -eq 1)
} catch {
    Add-Check 'script.exception' $false $_.Exception.Message
}

[pscustomobject]@{
    BaseUrl = $BaseUrl
    Passed = @($script:Results | Where-Object Pass).Count
    Failed = @($script:Results | Where-Object { -not $_.Pass }).Count
    Results = $script:Results
    State = $script:State
} | ConvertTo-Json -Depth 20
