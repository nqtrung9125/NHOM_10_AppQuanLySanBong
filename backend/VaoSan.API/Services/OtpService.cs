using System.Security.Cryptography;
using Microsoft.Extensions.Caching.Memory;
using VaoSan.API.DTOs;

namespace VaoSan.API.Services;

public enum OtpPurpose { Register, Login }

public sealed record PendingRegistration(string HoTen, string? Email, string Hash);

public sealed record OtpSubject(
    OtpPurpose Purpose, string? Phone, string? AccountId = null, string? VerifiedHash = null,
    PendingRegistration? Registration = null);

public sealed class OtpService([FromKeyedServices("otp")] IMemoryCache cache, TimeProvider time,
    IConfiguration config, IWebHostEnvironment env)
{
    private const int LifetimeSeconds = 300;
    private const int CooldownSeconds = 60;
    private const int AttemptLimit = 5;
    private static readonly TimeSpan Window = TimeSpan.FromMinutes(15);
    private readonly object gate = new();
    private readonly string? code = env.IsDevelopment() ? config["Otp:FixedCode"] : null;

    private sealed class Counter(DateTimeOffset until)
    {
        public DateTimeOffset Until { get; } = until;
        public int Count { get; set; }
    }

    private sealed record Challenge(OtpSubject Subject, DateTimeOffset Issued)
    {
        public int Failures { get; set; }
    }
    private sealed record Latest(string Id, DateTimeOffset Issued);

    public void CountStart(string identifier, string ip)
    {
        lock (gate)
        {
            var now = time.GetUtcNow();
            Count(now, ("start:ip:" + ip, 60), ("start:identifier:" + identifier, 10));
        }
    }

    public void CountAccountAttempt(string accountId)
    {
        lock (gate) Count(time.GetUtcNow(), ("start:account:" + accountId, 10));
    }

    public ChallengeResponse Issue(OtpSubject subject, string ip)
    {
        lock (gate) return IssueCore(subject, ip, time.GetUtcNow());
    }

    public ChallengeResponse Resend(string? id, string ip)
    {
        RequireEnabled();
        lock (gate)
        {
            var now = time.GetUtcNow();
            var previous = Find(id, now);
            if (previous.Failures >= AttemptLimit) throw AttemptError();
            return IssueCore(previous.Subject, ip, now);
        }
    }

    public void Cancel(string? id)
    {
        if (!ValidId(id)) throw UnknownChallenge();
        lock (gate) cache.Remove("challenge:" + id);
    }

    public OtpSubject Verify(string? id, string? supplied, OtpPurpose purpose, string ip)
    {
        RequireEnabled();
        lock (gate)
        {
            var now = time.GetUtcNow();
            Count(now, ("verify:ip:" + ip, 90));
            var challenge = Find(id, now);
            if (challenge.Subject.Purpose != purpose) throw UnknownChallenge();
            if (challenge.Failures >= AttemptLimit) throw AttemptError();
            RequireAttempts(challenge.Subject, now);
            if (!SixDigits(supplied))
                throw new AuthError(400, "INVALID_OTP_FORMAT", "Mã OTP phải gồm 6 chữ số.");
            if (!CryptographicOperations.FixedTimeEquals(
                    System.Text.Encoding.ASCII.GetBytes(code!), System.Text.Encoding.ASCII.GetBytes(supplied!)))
            {
                challenge.Failures++;
                foreach (var key in IdentityKeys("fail", challenge.Subject)) CounterFor(key, now).Count++;
                if (challenge.Failures >= AttemptLimit || IdentityKeys("fail", challenge.Subject)
                    .Any(key => CounterFor(key, now).Count >= AttemptLimit))
                    throw AttemptError();
                throw new AuthError(400, "OTP_INCORRECT", "Mã OTP không chính xác.");
            }
            cache.Remove("challenge:" + id);
            return challenge.Subject;
        }
    }

    public void RequireEnabled()
    {
        if (!SixDigits(code))
            throw new AuthError(503, "OTP_UNAVAILABLE", "Xác thực OTP hiện chưa khả dụng.");
    }

    public static bool SixDigits(string? value) =>
        value is { Length: 6 } && value.All(c => c is >= '0' and <= '9');

    private ChallengeResponse IssueCore(OtpSubject subject, string ip, DateTimeOffset now)
    {
        RequireEnabled();
        RequireAttempts(subject, now);
        var currentKey = $"current:{subject.Purpose}:{subject.AccountId ?? subject.Phone}";
        var previous = cache.Get<Latest>(currentKey);
        if (previous is not null)
        {
            var wait = (int)Math.Ceiling((previous.Issued.AddSeconds(CooldownSeconds) - now).TotalSeconds);
            if (wait > 0) throw RateError(wait);
        }

        var limits = IdentityKeys("issue", subject).Select(key => (key, 5))
            .Append(("issue:ip:" + ip, 30)).ToArray();
        Count(now, limits);
        var id = Convert.ToHexString(RandomNumberGenerator.GetBytes(32));
        Put("challenge:" + id, new Challenge(subject, now), TimeSpan.FromSeconds(LifetimeSeconds + 60));
        Put(currentKey, new Latest(id, now), TimeSpan.FromSeconds(LifetimeSeconds + 60));
        if (previous is not null) cache.Remove("challenge:" + previous.Id);
        return new ChallengeResponse(id, LifetimeSeconds, CooldownSeconds);
    }

    private Challenge Find(string? id, DateTimeOffset now)
    {
        if (!ValidId(id) || cache.Get<Challenge>("challenge:" + id) is not { } challenge)
            throw UnknownChallenge();
        if (now >= challenge.Issued.AddSeconds(LifetimeSeconds))
            throw new AuthError(400, "OTP_EXPIRED", "Phiên OTP đã hết hạn. Vui lòng thực hiện lại.");
        return challenge;
    }

    private void RequireAttempts(OtpSubject subject, DateTimeOffset now)
    {
        if (IdentityKeys("fail", subject).Any(key => CounterFor(key, now).Count >= AttemptLimit))
            throw AttemptError();
    }

    private static IEnumerable<string> IdentityKeys(string prefix, OtpSubject subject)
    {
        if (subject.Phone is not null) yield return prefix + ":phone:" + subject.Phone;
        if (subject.AccountId is not null) yield return prefix + ":account:" + subject.AccountId;
    }

    private void Count(DateTimeOffset now, params (string Key, int Limit)[] limits)
    {
        var counters = limits.Select(limit => (Counter: CounterFor(limit.Key, now), limit.Limit)).ToArray();
        foreach (var (counter, limit) in counters)
            if (counter.Count >= limit)
                throw RateError((int)Math.Ceiling((counter.Until - now).TotalSeconds));
        foreach (var (counter, _) in counters) counter.Count++;
    }

    private Counter CounterFor(string key, DateTimeOffset now)
    {
        if (cache.Get<Counter>(key) is { } counter && now < counter.Until) return counter;
        return Put(key, new Counter(now.Add(Window)), Window);
    }

    private T Put<T>(string key, T value, TimeSpan duration) where T : class
    {
        cache.Set(key, value, new MemoryCacheEntryOptions().SetSize(1)
            .SetPriority(CacheItemPriority.NeverRemove).SetAbsoluteExpiration(duration));
        if (!cache.TryGetValue(key, out T? stored) || !ReferenceEquals(stored, value))
            throw new AuthError(503, "OTP_UNAVAILABLE", "Xác thực OTP hiện chưa khả dụng.");
        return value;
    }

    private static bool ValidId(string? id) => id is { Length: 64 } &&
        id.All(c => c is >= '0' and <= '9' or >= 'A' and <= 'F');
    private static AuthError UnknownChallenge() =>
        new(400, "OTP_INVALID_CHALLENGE", "Phiên OTP không tồn tại hoặc đã được sử dụng.");
    private static AuthError AttemptError() =>
        new(429, "OTP_ATTEMPTS_EXCEEDED", "Đã vượt giới hạn nhập OTP. Vui lòng thử lại sau.");
    private static AuthError RateError(int seconds) =>
        new(429, "RATE_LIMITED", "Yêu cầu quá thường xuyên. Vui lòng thử lại sau.", Math.Max(1, seconds));
}
