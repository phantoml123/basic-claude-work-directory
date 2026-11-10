total = 0
while True:
    word = input("number or q? ")
    if word == "q":
        break
    total = total + int(word)
print("total", total)
