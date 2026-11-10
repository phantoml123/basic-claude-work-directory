def avg(nums):
    total = 0
    for n in nums:
        total = total + n
    return total / len(nums)

scores = [8, 5, 9]
scores.append(6)
print("avg:", avg(scores))
label = "best: " + max(scores)
print(label)
