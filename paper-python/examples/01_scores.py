def avg(nums):
    total = 0
    for n in nums:
        total = total + n
    return total / len(nums)

scores = [8, 5, 9]
extra = input("score? ")
scores.append(int(extra))
print("avg:", avg(scores))
label = "best: " + max(scores)
print(label)
