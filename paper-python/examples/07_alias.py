a = [1, 2]
b = a
b.append(3)
c = a[:]
c[0] = 99
print(a, b, c)
print(a[3])
